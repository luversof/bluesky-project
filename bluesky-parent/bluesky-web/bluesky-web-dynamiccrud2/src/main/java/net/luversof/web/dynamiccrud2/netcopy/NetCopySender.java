package net.luversof.web.dynamiccrud2.netcopy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import net.luversof.web.dynamiccrud2.admin.service.FieldService;
import net.luversof.web.dynamiccrud2.admin.service.MenuService;
import net.luversof.web.dynamiccrud2.config.Dynamiccrud2Properties;
import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.DbTable;
import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.FieldItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.MainMenuItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.MenuItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.ProjectItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.QueryItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.TableItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.TableRefItem;
import tools.jackson.databind.json.JsonMapper;

/** 보내는 망: 고른 메뉴의 설정을 묶어 받는 망 DMT2 에 검사 · 저장을 요청한다(UDP-6625). 권한 확인은 부르는 쪽(관리 화면 컨트롤러)이 한다 */
@Service
public class NetCopySender {

  /** 받는 망이 어느 공개 키로 확인할지 고르는 머리글(보낸 망 이름) */
  public static final String SOURCE_HEADER = "X-Netcopy-Source";

  private static final JsonMapper JSON = JsonMapper.builder().build();

  /** 받는 망에 보내는 몸통. bundle 은 표의 해시와 맞추려고 JSON 글자 그대로 */
  public record Envelope(String ticket, String bundle) {}

  private final MenuService menuService;
  private final FieldService fieldService;
  private final NetCopyTicket ticket;
  private final Dynamiccrud2Properties properties;
  private final net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver resolver;
  private final net.luversof.web.dynamiccrud2.menu.service.RowSigner rowSigner;

  public NetCopySender(
      MenuService menuService,
      FieldService fieldService,
      NetCopyTicket ticket,
      Dynamiccrud2Properties properties,
      net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver resolver,
      net.luversof.web.dynamiccrud2.menu.service.RowSigner rowSigner) {
    this.menuService = menuService;
    this.fieldService = fieldService;
    this.ticket = ticket;
    this.properties = properties;
    this.resolver = resolver;
    this.rowSigner = rowSigner;
  }

  /** 받는 망에서 실패한 메뉴를 빼고 다시 보낼 때 쓰는, 메뉴 위치(프로젝트/대메뉴/메뉴) → id */
  public LinkedHashMap<String, UUID> paths(Collection<UUID> menuIds) {
    var paths = new LinkedHashMap<String, UUID>();
    for (var id : menuIds) {
      var menu = menuService.getMenu(id);
      var mainMenu = menuService.getMainMenu(menu.getMainMenuId());
      var project = menuService.getProject(mainMenu.getProjectId());
      paths.put(project.getCode() + "/" + mainMenu.getCode() + "/" + menu.getCode(), id);
    }
    return paths;
  }

  /** 고른 메뉴의 프로젝트 · 대메뉴 · 메뉴 · 쿼리 · 기준 테이블 필드 설정 */
  public SettingsBundle bundle(Collection<UUID> menuIds) {
    var projects = new LinkedHashMap<UUID, ProjectItem>();
    var mainMenus = new LinkedHashMap<UUID, MainMenuItem>();
    var tables = new LinkedHashMap<UUID, TableItem>();
    for (var id : menuIds) {
      var menu = menuService.getMenu(id);
      var mainMenu = menuService.getMainMenu(menu.getMainMenuId());
      var project = menuService.getProject(mainMenu.getProjectId());
      var base = fieldService.get(menu.getDbTableId());
      tables.computeIfAbsent(base.getId(), key -> tableItem(base));
      var projectItem =
          projects.computeIfAbsent(
              project.getId(),
              key ->
                  new ProjectItem(
                      project.getCode(),
                      project.getName(),
                      project.getDisplayOrder(),
                      project.isEnableDisplay(),
                      new ArrayList<>()));
      var mainItem =
          mainMenus.computeIfAbsent(
              mainMenu.getId(),
              key -> {
                var item =
                    new MainMenuItem(
                        mainMenu.getCode(),
                        mainMenu.getName(),
                        mainMenu.getDisplayOrder(),
                        mainMenu.isEnableDisplay(),
                        new ArrayList<>());
                projectItem.mainMenus().add(item);
                return item;
              });
      mainItem.menus().add(menuItem(menu, base));
    }
    return new SettingsBundle(List.copyOf(projects.values()), List.copyOf(tables.values()));
  }

  /** 브라우저가 받는 망에 직접 보낼 것: 받는 망 주소 · 서명한 표 · 내용(JSON 글자) */
  public record Prepared(String url, String ticket, String bundle) {}

  /** 고른 메뉴를 묶고 표에 서명한다. 받는 망 호출은 브라우저가 한다(사용자 결정 11-30 - 망끼리 서버는 서로 닿지 않는다) */
  public Prepared prepare(String target, String user, Collection<UUID> menuIds) {
    var url = properties.netcopyTargets().get(target);
    if (url == null) {
      throw new IllegalArgumentException(Msg.t("netcopy.error.unknownTarget", target));
    }
    var body = JSON.writeValueAsString(bundle(menuIds));
    return new Prepared(url, ticket.issue(user, target, "settings", body), body);
  }

  /**
   * 데이터 복사(UDP-6626): 목록에서 고른 행(서명 확인)을 기준 테이블 키로 다시 읽어 테이블 칸 전체를 묶고 표에 서명한다. 목록 칸만 보내면 받는 쪽 행이 반쪽이
   * 될 수 있다(조인 · 계산 칸, 숨긴 칸).
   *
   * @throws IllegalArgumentException 목록에 행 키 칸이 없거나 행이 그 사이 사라졌을 때
   */
  public Prepared prepareData(
      String target, String user, UUID menuId, List<String> signedRows, String mode) {
    var url = properties.netcopyTargets().get(target);
    if (url == null) {
      throw new IllegalArgumentException(Msg.t("netcopy.error.unknownTarget", target));
    }
    var menu = menuService.getMenu(menuId);
    var mainMenu = menuService.getMainMenu(menu.getMainMenuId());
    var project = menuService.getProject(mainMenu.getProjectId());
    var base = fieldService.get(menu.getDbTableId());
    var adapter = resolver.resolve(base.getConnectionName());
    var ref =
        new net.luversof.web.dynamiccrud2.adapter.TableRef(
            base.getCatalogName(), base.getSchemaName(), base.getTableName());
    var meta = adapter.readTable(ref);
    var key = meta.rowKey();
    var columns =
        meta.columns().stream()
            .map(net.luversof.web.dynamiccrud2.adapter.ColumnMeta::name)
            .toList();
    var fields = new LinkedHashMap<String, net.luversof.web.dynamiccrud2.domain.DbField>();
    base.getFields().forEach(f -> fields.put(f.getColumnName(), f));
    var rows = new ArrayList<java.util.Map<String, Object>>();
    for (var signed : signedRows) {
      java.util.Map<String, String> listed =
          JSON.readValue(
              rowSigner.verify(menuId, signed),
              new tools.jackson.core.type.TypeReference<java.util.Map<String, String>>() {});
      if (key.isEmpty() || !listed.keySet().containsAll(key)) {
        throw new IllegalArgumentException(Msg.t("netcopy.data.noRowKey", String.join(", ", key)));
      }
      var keys = new LinkedHashMap<String, Object>();
      key.forEach(k ->
          keys.put(
              k,
              net.luversof.web.dynamiccrud2.menu.service.ValueConverter.toBindValue(
                  listed.get(k), fields.get(k))));
      var current = adapter.currentRow(ref, columns, keys);
      if (current == null) {
        throw new IllegalArgumentException(Msg.t("menu.action.rowGone"));
      }
      var row = new LinkedHashMap<String, Object>();
      for (int i = 0; i < columns.size(); i++) {
        row.put(columns.get(i), transport(current.get(i)));
      }
      rows.add(row);
    }
    var body =
        JSON.writeValueAsString(
            new DataBundle(
                project.getCode(),
                mainMenu.getCode(),
                menu.getCode(),
                refOf(base),
                columns,
                rows,
                DataBundle.INSERT.equals(mode) ? DataBundle.INSERT : DataBundle.UPSERT));
    return new Prepared(url, ticket.issue(user, target, "data", body), body);
  }

  /** 문서 · 배열 · 숫자 · 참거짓은 그대로(Mongo), 나머지는 목록과 같은 글자 */
  // shortcut: 일시는 목록과 같이 초까지(toText) - 밀리초 칸이 있는 테이블을 옮기게 되면 그때 정밀도를 살린다
  private static Object transport(Object value) {
    if (value == null
        || value instanceof java.util.Map
        || value instanceof java.util.List
        || value instanceof Number
        || value instanceof Boolean) {
      return value;
    }
    return net.luversof.web.dynamiccrud2.menu.service.ValueConverter.toText(value);
  }

  private MenuItem menuItem(Menu menu, DbTable base) {
    var queries =
        menu.getQueries().stream()
            .map(q ->
                new QueryItem(
                    q.getKind().name(),
                    q.getName(),
                    q.getQueryText(),
                    q.getParamSettings(),
                    q.getAuthority(),
                    q.getDisplayOrder()))
            .toList();
    return new MenuItem(
        menu.getCode(),
        menu.getName(),
        menu.getAuthority(),
        menu.getDisplayOrder(),
        menu.isEnableDisplay(),
        menu.settingOptions(),
        refOf(base),
        queries);
  }

  private static TableItem tableItem(DbTable table) {
    var fields =
        table.getFields().stream()
            .map(f -> new FieldItem(f.getColumnName(), f.isVirtual(), f.getOptions()))
            .toList();
    return new TableItem(refOf(table), table.getOptions(), fields);
  }

  private static TableRefItem refOf(DbTable table) {
    return new TableRefItem(
        table.getConnectionName(),
        table.getCatalogName(),
        table.getSchemaName(),
        table.getTableName());
  }
}

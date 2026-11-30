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

  public NetCopySender(
      MenuService menuService,
      FieldService fieldService,
      NetCopyTicket ticket,
      Dynamiccrud2Properties properties) {
    this.menuService = menuService;
    this.fieldService = fieldService;
    this.ticket = ticket;
    this.properties = properties;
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
        menu.getOptions(),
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

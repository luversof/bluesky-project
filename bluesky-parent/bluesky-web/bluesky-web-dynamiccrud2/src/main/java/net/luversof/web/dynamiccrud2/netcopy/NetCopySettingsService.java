package net.luversof.web.dynamiccrud2.netcopy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver;
import net.luversof.web.dynamiccrud2.adapter.TableRef;
import net.luversof.web.dynamiccrud2.admin.service.FieldService;
import net.luversof.web.dynamiccrud2.admin.service.MenuService;
import net.luversof.web.dynamiccrud2.admin.service.QueryService;
import net.luversof.web.dynamiccrud2.admin.service.SettingLogService;
import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.DbField;
import net.luversof.web.dynamiccrud2.domain.DbTable;
import net.luversof.web.dynamiccrud2.domain.MainMenu;
import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.domain.MenuQuery;
import net.luversof.web.dynamiccrud2.domain.ParamSetting;
import net.luversof.web.dynamiccrud2.domain.Project;
import net.luversof.web.dynamiccrud2.domain.QueryKind;
import net.luversof.web.dynamiccrud2.domain.SearchSettings;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Action;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Target;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.FieldItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.MenuItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.TableItem;
import net.luversof.web.dynamiccrud2.netcopy.SettingsBundle.TableRefItem;
import net.luversof.web.dynamiccrud2.repository.DbTableRepository;
import net.luversof.web.dynamiccrud2.repository.MainMenuRepository;
import net.luversof.web.dynamiccrud2.repository.MenuRepository;
import net.luversof.web.dynamiccrud2.repository.ProjectRepository;

/**
 * 받는 망: 망복사 설정 검사 · 저장(UDP-6625). 검사와 저장은 같은 저장 코드를 한 트랜잭션에서 돌리고, 검사는 끝에 되돌린다 - 검사 결과와 실제 저장이 어긋나지
 * 않게. 프로젝트 · 메뉴 · 쿼리는 관리 화면과 같은 서비스로 저장해 검증(code · 연결 · 테이블 · 쿼리 DB 확인)과 설정 변경 이력을 그대로 얻는다. 하나라도
 * 실패하면 저장하지 않는다(사용자 결정 11-30 - 설정 DB 하나라 전부 또는 전무).
 */
@Service
public class NetCopySettingsService {

  public enum Status {
    NEW,
    CHANGED,
    SAME,
    FAIL
  }

  /** kind = PROJECT · MAIN_MENU · MENU · TABLE, path = 화면에 보일 위치, changes = 바뀌는 항목 이름 */
  public record ItemResult(
      String kind, String path, Status status, List<String> changes, String reason) {}

  public record Result(List<ItemResult> items, boolean applied) {

    public long failures() {
      return items.stream().filter(i -> i.status() == Status.FAIL).count();
    }
  }

  private final ProjectRepository projectRepository;
  private final MainMenuRepository mainMenuRepository;
  private final MenuRepository menuRepository;
  private final DbTableRepository dbTableRepository;
  private final MenuService menuService;
  private final QueryService queryService;
  private final FieldService fieldService;
  private final DatabaseAdapterResolver resolver;
  private final SettingLogService settingLog;
  private final TransactionTemplate transaction;

  public NetCopySettingsService(
      ProjectRepository projectRepository,
      MainMenuRepository mainMenuRepository,
      MenuRepository menuRepository,
      DbTableRepository dbTableRepository,
      MenuService menuService,
      QueryService queryService,
      FieldService fieldService,
      DatabaseAdapterResolver resolver,
      SettingLogService settingLog,
      @Qualifier("dynamiccrud2TransactionManager") PlatformTransactionManager transactionManager) {
    this.projectRepository = projectRepository;
    this.mainMenuRepository = mainMenuRepository;
    this.menuRepository = menuRepository;
    this.dbTableRepository = dbTableRepository;
    this.menuService = menuService;
    this.queryService = queryService;
    this.fieldService = fieldService;
    this.resolver = resolver;
    this.settingLog = settingLog;
    this.transaction = new TransactionTemplate(transactionManager);
  }

  /**
   * @param actor 설정 변경 이력에 남길 이름(보낸 망 · 누른 사람)
   * @param apply false = 검사만(끝에 되돌림)
   */
  public Result run(SettingsBundle bundle, String actor, boolean apply) {
    var context = SecurityContextHolder.getContext();
    var previous = context.getAuthentication();
    context.setAuthentication(new UsernamePasswordAuthenticationToken(actor, "N/A", List.of()));
    try {
      return transaction.execute(status -> {
        var items = new ArrayList<ItemResult>();
        // 필드 설정을 먼저 - 쿼리 저장이 필드(입력 형식)로 검사한다
        for (var table : bundle.tables()) {
          items.add(applyTable(table));
        }
        for (var project : sorted(bundle.projects(), SettingsBundle.ProjectItem::displayOrder)) {
          var projectResult = applyProject(project);
          items.add(projectResult.result());
          for (var mainMenu :
              sorted(project.mainMenus(), SettingsBundle.MainMenuItem::displayOrder)) {
            var mainPath = project.code() + "/" + mainMenu.code();
            if (projectResult.saved() == null) {
              items.add(
                  new ItemResult(
                      "MAIN_MENU",
                      mainPath,
                      Status.FAIL,
                      List.of(),
                      Msg.t("netcopy.reason.parentFailed")));
              continue;
            }
            var mainResult = applyMainMenu(projectResult.saved(), mainMenu, mainPath);
            items.add(mainResult.result());
            for (var menu : sorted(mainMenu.menus(), MenuItem::displayOrder)) {
              var path = mainPath + "/" + menu.code();
              items.add(
                  mainResult.saved() == null
                      ? new ItemResult(
                          "MENU",
                          path,
                          Status.FAIL,
                          List.of(),
                          Msg.t("netcopy.reason.parentFailed"))
                      : applyMenu(mainResult.saved(), menu, path));
            }
          }
        }
        var result =
            new Result(items, apply && items.stream().noneMatch(i -> i.status() == Status.FAIL));
        if (!result.applied()) {
          status.setRollbackOnly();
        }
        return result;
      });
    } finally {
      context.setAuthentication(previous);
    }
  }

  private record Saved<T>(ItemResult result, T saved) {}

  private Saved<Project> applyProject(SettingsBundle.ProjectItem item) {
    try {
      var existing = projectRepository.findByCode(item.code()).orElse(null);
      var before = existing == null ? null : SettingLogService.snapshot(existing);
      var saved =
          menuService.saveProject(
              existing == null ? null : existing.getId(), item.code(), item.name());
      if (saved.isEnableDisplay() != item.enableDisplay()) {
        menuService.setProjectDisplay(saved.getId(), item.enableDisplay());
        saved = menuService.getProject(saved.getId());
      }
      return new Saved<>(
          result("PROJECT", item.code(), before, SettingLogService.snapshot(saved)), saved);
    } catch (RuntimeException e) {
      return new Saved<>(fail("PROJECT", item.code(), e), null);
    }
  }

  private Saved<MainMenu> applyMainMenu(
      Project project, SettingsBundle.MainMenuItem item, String path) {
    try {
      var existing =
          mainMenuRepository.findByProjectIdAndCode(project.getId(), item.code()).orElse(null);
      var before = existing == null ? null : SettingLogService.snapshot(existing);
      var saved =
          menuService.saveMainMenu(
              existing == null ? null : existing.getId(),
              project.getId(),
              item.code(),
              item.name());
      if (saved.isEnableDisplay() != item.enableDisplay()) {
        menuService.setMainMenuDisplay(saved.getId(), item.enableDisplay());
        saved = menuService.getMainMenu(saved.getId());
      }
      return new Saved<>(
          result("MAIN_MENU", path, before, SettingLogService.snapshot(saved)), saved);
    } catch (RuntimeException e) {
      return new Saved<>(fail("MAIN_MENU", path, e), null);
    }
  }

  private ItemResult applyMenu(MainMenu mainMenu, MenuItem item, String path) {
    try {
      var ref = item.table();
      var existing =
          menuRepository.findByMainMenuIdAndCode(mainMenu.getId(), item.code()).orElse(null);
      if (existing != null) {
        var base = fieldService.get(existing.getDbTableId());
        if (!sameTable(base, ref)) {
          throw new IllegalArgumentException(
              Msg.t("netcopy.reason.otherTable", location(base), ref.display()));
        }
      }
      var before = existing == null ? null : menuSnapshot(existing);
      var menu =
          existing != null
              ? existing
              : menuService.createMenu(
                  mainMenu.getId(), item.code(), item.name(), ref.connectionName(), tableRef(ref));
      menuService.updateMenu(
          menu.getId(),
          item.code(),
          item.name(),
          item.authority(),
          pageSizeOf(item),
          excelOf(item),
          item.enableDisplay());
      saveQueries(menu.getId(), item.queries());
      // 사람이 정하는 나머지 설정(검색 · 조회 목록 열 구성 등 options 키)은 통째로
      menu = menuService.getMenu(menu.getId());
      var optionsBefore = SettingLogService.snapshot(menu);
      var searchBefore = SettingLogService.snapshot(SearchSettings.of(menu.getSearchSettings()));
      menu.setOptions(item.options() == null ? null : new LinkedHashMap<>(item.options()));
      var saved = menuRepository.save(menu);
      settingLog.record(
          Target.MENU,
          Action.UPDATE,
          saved.getId(),
          saved.getName(),
          null,
          saved.getId(),
          optionsBefore,
          SettingLogService.snapshot(saved));
      settingLog.record(
          Target.SEARCH,
          Action.UPDATE,
          saved.getId(),
          saved.getName(),
          null,
          saved.getId(),
          searchBefore,
          SettingLogService.snapshot(SearchSettings.of(saved.getSearchSettings())));
      return result("MENU", path, before, menuSnapshot(saved));
    } catch (RuntimeException e) {
      return fail("MENU", path, e);
    }
  }

  /** 쿼리는 종류 + 이름으로 짝을 짓는다(조회는 메뉴당 하나). 받는 쪽에만 있는 입력 · 수정 · 삭제 작업은 지운다 */
  private void saveQueries(UUID menuId, List<SettingsBundle.QueryItem> incoming) {
    var used = new HashSet<UUID>();
    for (var item : sorted(incoming, SettingsBundle.QueryItem::displayOrder)) {
      var kind = QueryKind.valueOf(item.kind());
      var match =
          menuService.getMenu(menuId).getQueries().stream()
              .filter(q -> q.getKind() == kind && !used.contains(q.getId()))
              .filter(q -> kind == QueryKind.READ || Objects.equals(q.getName(), item.name()))
              .findFirst()
              .orElse(null);
      var params = new LinkedHashMap<String, ParamSetting>();
      if (item.paramSettings() != null) {
        item.paramSettings().forEach((name, value) -> params.put(name, ParamSetting.from(value)));
      }
      var saved =
          queryService.save(
              menuId,
              match == null ? null : match.getId(),
              kind,
              item.name(),
              item.queryText(),
              params,
              item.authority());
      saved.getQueries().stream()
          .filter(q ->
              q.getKind() == kind
                  && Objects.equals(q.getName(), item.name())
                  && !used.contains(q.getId()))
          .findFirst()
          .ifPresent(q -> used.add(q.getId()));
    }
    for (var query : List.copyOf(menuService.getMenu(menuId).getQueries())) {
      if (query.getKind() != QueryKind.READ && !used.contains(query.getId())) {
        queryService.delete(menuId, query.getId());
      }
    }
  }

  private ItemResult applyTable(TableItem item) {
    var path = item.ref().display();
    try {
      var adapter = resolver.resolve(item.ref().connectionName());
      var dbTable =
          fieldService.registerOrGet(
              item.ref().connectionName(), adapter.readTable(tableRef(item.ref())));
      var before = fieldSnapshot(dbTable);
      var byName = new LinkedHashMap<String, DbField>();
      dbTable.getFields().forEach(f -> byName.put(f.getColumnName(), f));
      var missing = new ArrayList<String>();
      for (FieldItem incoming : item.fields()) {
        var field = byName.get(incoming.columnName());
        if (field == null && incoming.virtual()) {
          field = new DbField();
          field.setColumnName(incoming.columnName());
          field.setVirtual(true);
          dbTable.getFields().add(field);
        }
        if (field == null) {
          missing.add(incoming.columnName());
          continue;
        }
        var fieldBefore = SettingLogService.snapshot(field);
        // 정렬 허용 · 수정 가능은 사람이 정하지 않았으면 그 망 DB(인덱스 · 키)에서 읽는 값 - 받는 망 값을 둔다(옮겨도 다시 읽기가 되돌려 늘 "바뀜")
        var sortable = field.isSortable();
        var updatable = field.getUpdatable();
        field.setOptions(
            incoming.options() == null ? null : new LinkedHashMap<>(incoming.options()));
        if (!field.isSortableUserSet()) {
          field.setSortable(sortable);
        }
        if (!field.isUpdatableUserSet()) {
          field.setUpdatable(updatable);
        }
        settingLog.record(
            Target.FIELD,
            Action.UPDATE,
            dbTable.getId(),
            dbTable.getTableName() + "." + field.getColumnName(),
            null,
            null,
            fieldBefore,
            SettingLogService.snapshot(field));
      }
      dbTable.setOptions(item.options() == null ? null : new LinkedHashMap<>(item.options()));
      var saved = dbTableRepository.save(dbTable);
      var result = result("TABLE", path, before, fieldSnapshot(saved));
      // 받는 망 DB 에 없는 컬럼은 실패가 아니라 알림(그 필드 설정만 못 옮긴다)
      return missing.isEmpty()
          ? result
          : new ItemResult(
              result.kind(),
              path,
              result.status(),
              result.changes(),
              Msg.t("netcopy.reason.missingColumns", String.join(", ", missing)));
    } catch (RuntimeException e) {
      return fail("TABLE", path, e);
    }
  }

  // ---- 비교 ----

  private Map<String, String> menuSnapshot(Menu menu) {
    var map = new LinkedHashMap<>(SettingLogService.snapshot(menu));
    map.putAll(SettingLogService.snapshot(SearchSettings.of(menu.getSearchSettings())));
    for (MenuQuery query : menu.getQueries()) {
      var prefix = Msg.t("query.kind." + query.getKind().name()) + " " + query.getName() + " · ";
      // 파라미터가 없는 쿼리는 null(메뉴 등록 때) · {}(쿼리 저장 뒤) 둘 다 있다 - 같은 것으로
      SettingLogService.snapshot(query)
          .forEach((k, v) -> map.put(prefix + k, "{}".equals(v) ? null : v));
    }
    return map;
  }

  private static Map<String, String> fieldSnapshot(DbTable dbTable) {
    var map = new LinkedHashMap<String, String>();
    // 테이블 단위 설정(망복사 기준 칸 등) - 빠지면 바뀌어도 같음으로 보였다(rc -> sb 시험 11-30)
    map.put("copyKeys", String.join(", ", dbTable.getCopyKeys()));
    dbTable.getFields().stream()
        .sorted(Comparator.comparing(DbField::getColumnName))
        .forEach(f ->
            SettingLogService.snapshot(f)
                .forEach((k, v) -> map.put(f.getColumnName() + " · " + k, v)));
    return map;
  }

  private static ItemResult result(
      String kind, String path, Map<String, String> before, Map<String, String> after) {
    if (before == null) {
      return new ItemResult(kind, path, Status.NEW, List.of(), null);
    }
    var changes = new ArrayList<String>();
    var keys = new java.util.LinkedHashSet<>(before.keySet());
    keys.addAll(after.keySet());
    for (var key : keys) {
      if (!Objects.equals(before.get(key), after.get(key))) {
        changes.add(label(key));
      }
    }
    return new ItemResult(
        kind, path, changes.isEmpty() ? Status.SAME : Status.CHANGED, changes, null);
  }

  /** 스냅숏 항목 이름 → 화면 이름(설정 이력과 같은 setting.field.*). "앞 · 항목" 꼴은 뒤만 바꾼다 */
  static String label(String key) {
    var dot = key.lastIndexOf(" · ");
    var head = dot < 0 ? "" : key.substring(0, dot + 3);
    var tail = dot < 0 ? key : key.substring(dot + 3);
    try {
      return head + Msg.t("setting.field." + tail);
    } catch (org.springframework.context.NoSuchMessageException e) {
      return key;
    }
  }

  /** 사유는 화면 문구로(쿼리 오류 코드는 QueryErrorCode 문구, DB 오류는 가장 안쪽 원인 첫 줄 - 1차 가져오기와 같게) */
  private static ItemResult fail(String kind, String path, RuntimeException e) {
    String message;
    if (e instanceof io.github.luversof.boot.exception.BlueskyException brick) {
      message = net.luversof.web.dynamiccrud2.adapter.QueryErrorCode.messageOf(brick);
      message = message == null ? String.valueOf(brick.getErrorCode()) : message;
    } else {
      message =
          e instanceof org.springframework.dao.DataAccessException dae
              ? dae.getMostSpecificCause().getMessage()
              : e.getMessage();
      message =
          message == null
              ? e.getClass().getSimpleName()
              : message.lines().findFirst().orElse(message);
    }
    return new ItemResult(kind, path, Status.FAIL, List.of(), message);
  }

  private static boolean sameTable(DbTable base, TableRefItem ref) {
    return base.getConnectionName().equals(ref.connectionName())
        && Objects.equals(blank(base.getCatalogName()), blank(ref.catalogName()))
        && Objects.equals(blank(base.getSchemaName()), blank(ref.schemaName()))
        && base.getTableName().equals(ref.tableName());
  }

  private static String location(DbTable base) {
    return new TableRefItem(
            base.getConnectionName(),
            base.getCatalogName(),
            base.getSchemaName(),
            base.getTableName())
        .display();
  }

  private static String blank(String value) {
    return value == null ? "" : value;
  }

  private static TableRef tableRef(TableRefItem ref) {
    return new TableRef(ref.catalogName(), ref.schemaName(), ref.tableName());
  }

  private static int pageSizeOf(MenuItem item) {
    return item.options() != null && item.options().get("pageSize") instanceof Number n
        ? n.intValue()
        : 15;
  }

  private static boolean excelOf(MenuItem item) {
    return item.options() != null && Boolean.TRUE.equals(item.options().get("enableExcel"));
  }

  private static <T> List<T> sorted(List<T> items, java.util.function.ToIntFunction<T> order) {
    return items == null
        ? List.of()
        : items.stream().sorted(Comparator.comparingInt(order)).toList();
  }
}

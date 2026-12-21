package net.luversof.web.dynamiccrud2.netcopy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;

import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapter;
import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver;
import net.luversof.web.dynamiccrud2.adapter.TableMeta;
import net.luversof.web.dynamiccrud2.adapter.TableRef;
import net.luversof.web.dynamiccrud2.admin.service.FieldService;
import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.ChangeLog;
import net.luversof.web.dynamiccrud2.domain.DbField;
import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.domain.QueryKind;
import net.luversof.web.dynamiccrud2.menu.service.ValueConverter;
import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.ItemResult;
import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Result;
import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Status;
import net.luversof.web.dynamiccrud2.repository.ChangeLogRepository;
import net.luversof.web.dynamiccrud2.repository.MainMenuRepository;
import net.luversof.web.dynamiccrud2.repository.MenuRepository;
import net.luversof.web.dynamiccrud2.repository.ProjectRepository;

/**
 * 받는 망: 망복사 데이터 검사 · 저장(UDP-6626, 사용자 결정 11-30). 같은 code 경로 메뉴의 기준 테이블에 키로 짝을 지어 있으면 바뀐 칸만 고치고 없으면
 * 넣는다. 짝 맞출 키: 자동 증가가 아닌 PK → 유니크 키 → 테이블 설정 복사 기준 칸(options.copyKeys) → 없으면 불가. 자동 증가 컬럼 · Mongo
 * ObjectId _id 는 망마다 달라 보내도 쓰지 않는다(받는 망이 만든다, 고칠 때도 안 바꾼다). 저장은 행마다(대상 DB 가 메뉴마다 달라 한 번에 묶지 않는다) -
 * 실패한 행만 결과에 남는다.
 */
@Service
public class NetCopyDataService {

  static final String COPY_KEYS = "copyKeys";

  private final ProjectRepository projectRepository;
  private final MainMenuRepository mainMenuRepository;
  private final MenuRepository menuRepository;
  private final ChangeLogRepository changeLogRepository;
  private final FieldService fieldService;
  private final DatabaseAdapterResolver resolver;

  public NetCopyDataService(
      ProjectRepository projectRepository,
      MainMenuRepository mainMenuRepository,
      MenuRepository menuRepository,
      ChangeLogRepository changeLogRepository,
      FieldService fieldService,
      DatabaseAdapterResolver resolver) {
    this.projectRepository = projectRepository;
    this.mainMenuRepository = mainMenuRepository;
    this.menuRepository = menuRepository;
    this.changeLogRepository = changeLogRepository;
    this.fieldService = fieldService;
    this.resolver = resolver;
  }

  public Result run(DataBundle bundle, String actor, boolean apply) {
    var menu =
        projectRepository
            .findByCode(bundle.project())
            .flatMap(p -> mainMenuRepository.findByProjectIdAndCode(p.getId(), bundle.mainMenu()))
            .flatMap(mm -> menuRepository.findByMainMenuIdAndCode(mm.getId(), bundle.menu()))
            .orElse(null);
    if (menu == null) {
      return failAll(bundle.path(), Msg.t("netcopy.data.noMenu"));
    }
    var base = fieldService.get(menu.getDbTableId());
    var ref = bundle.table();
    if (!base.getConnectionName().equals(ref.connectionName())
        || !base.getTableName().equals(ref.tableName())) {
      return failAll(
          bundle.path(),
          Msg.t(
              "netcopy.reason.otherTable",
              base.getConnectionName() + " / " + base.getTableName(),
              ref.display()));
    }
    var table = new TableRef(base.getCatalogName(), base.getSchemaName(), base.getTableName());
    DatabaseAdapter adapter;
    TableMeta meta;
    try {
      adapter = resolver.resolve(base.getConnectionName());
      meta = adapter.readTable(table);
    } catch (RuntimeException e) {
      return failAll(bundle.path(), e.getMessage());
    }
    var fields = new LinkedHashMap<String, DbField>();
    base.getFields().forEach(f -> fields.put(f.getColumnName(), f));
    // Mongo 는 칸이 정해져 있지 않다(문서를 보고 읽은 칸뿐 - 빈 컬렉션이면 거의 없다) - 보낸 칸을 그대로 받는다(rc -> sb 시험 11-30)
    var existing =
        "MongoDB".equals(adapter.databaseType())
            ? bundle.columns()
            : meta.columns().stream().map(c -> c.name()).toList();
    var auto = new java.util.HashSet<String>();
    meta.columns().stream().filter(c -> c.autoIncrement()).forEach(c -> auto.add(c.name()));
    if (bundle.columns().contains("_id")
        && bundle.rows().stream()
            .allMatch(r -> String.valueOf(r.get("_id")).matches("[0-9a-f]{24}"))) {
      auto.add("_id");
    }
    // 늘 새로 넣기는 짝을 맞추지 않는다 - 키가 없어도 된다
    var key =
        bundle.insertOnly()
            ? List.<String>of()
            : keyOf(meta, base.getOptions(), auto, bundle.columns());
    if (key == null) {
      var autoKey = meta.primaryKey().stream().filter(auto::contains).toList();
      return failAll(
          bundle.path(),
          autoKey.isEmpty()
              ? Msg.t("netcopy.data.noKey", base.getTableName())
              : Msg.t("netcopy.data.noKeyAuto", base.getTableName(), String.join(", ", autoKey)));
    }
    var columns =
        bundle.columns().stream()
            .filter(existing::contains)
            .filter(c -> !auto.contains(c) && !key.contains(c))
            .toList();
    var missing = bundle.columns().stream().filter(c -> !existing.contains(c)).toList();
    var note =
        missing.isEmpty()
            ? null
            : Msg.t("netcopy.reason.missingColumns", String.join(", ", missing));

    var items = new ArrayList<ItemResult>();
    var inserted = 0;
    var updated = 0;
    for (int i = 0; i < bundle.rows().size(); i++) {
      var row = bundle.rows().get(i);
      var path =
          "#"
              + (i + 1)
              + (key.isEmpty()
                  ? ""
                  : " " + String.join(", ", key.stream().map(k -> k + "=" + row.get(k)).toList()));
      try {
        var keys = new LinkedHashMap<String, Object>();
        key.forEach(k -> keys.put(k, bind(row.get(k), fields.get(k))));
        // 키가 NULL 이면 col = NULL 이 늘 0건이라 복사할 때마다 새 행이 쌓인다
        var nullKeys = key.stream().filter(k -> keys.get(k) == null).toList();
        if (!nullKeys.isEmpty()) {
          throw new IllegalArgumentException(
              Msg.t("netcopy.reason.nullKey", String.join(", ", nullKeys)));
        }
        var read = new ArrayList<String>(key);
        read.addAll(columns);
        var current = bundle.insertOnly() ? null : adapter.currentRow(table, read, keys);
        if (current == null) {
          if (apply) {
            var values = new LinkedHashMap<String, Object>(keys);
            columns.forEach(c -> values.put(c, bind(row.get(c), fields.get(c))));
            adapter.insertRows(table, List.of(values));
            inserted++;
          }
          items.add(new ItemResult("ROW", path, Status.NEW, List.of(), note));
          continue;
        }
        var changed = new LinkedHashMap<String, Object>();
        for (int c = 0; c < columns.size(); c++) {
          var column = columns.get(c);
          if (!Objects.equals(text(current.get(key.size() + c)), text(row.get(column)))) {
            changed.put(column, bind(row.get(column), fields.get(column)));
          }
        }
        if (apply && !changed.isEmpty()) {
          adapter.updateRow(table, keys, changed);
          updated++;
        }
        items.add(
            new ItemResult(
                "ROW",
                path,
                changed.isEmpty() ? Status.SAME : Status.CHANGED,
                List.copyOf(changed.keySet()),
                note));
      } catch (RuntimeException e) {
        items.add(new ItemResult("ROW", path, Status.FAIL, List.of(), messageOf(e)));
      }
    }
    if (apply && inserted + updated > 0) {
      record(menu, actor, inserted, updated);
    }
    return new Result(items, apply);
  }

  /** 짝 맞출 키: 자동 증가가 아닌 PK → 유니크 키 → 테이블 설정의 복사 기준 칸. 보낸 칸에 다 있어야 한다 */
  static List<String> keyOf(
      TableMeta meta,
      Map<String, Object> tableOptions,
      java.util.Set<String> auto,
      List<String> sent) {
    var candidates = new ArrayList<List<String>>();
    candidates.add(meta.primaryKey());
    candidates.addAll(meta.uniqueKeys());
    if (tableOptions != null && tableOptions.get(COPY_KEYS) instanceof List<?> list) {
      candidates.add(list.stream().map(String::valueOf).toList());
    }
    return candidates.stream()
        .filter(k -> !k.isEmpty() && k.stream().noneMatch(auto::contains) && sent.containsAll(k))
        .findFirst()
        .orElse(null);
  }

  /** 글자는 받는 망 필드 입력 형식으로(목록 · 작업과 같은 변환), Mongo 문서 · 배열 · 숫자 · 참거짓은 그대로 */
  private static Object bind(Object value, DbField field) {
    return value instanceof String text ? ValueConverter.toBindValue(text, field) : value;
  }

  private static String text(Object value) {
    return value == null ? "" : ValueConverter.toText(value);
  }

  /** 데이터 변경 이력에 한 줄(어느 망에서 · 몇 행). 조회 작업 id 로 남겨 되돌리기 대상이 되지 않는다 */
  private void record(Menu menu, String actor, int inserted, int updated) {
    var read =
        menu.getQueries().stream()
            .filter(q -> q.getKind() == QueryKind.READ)
            .findFirst()
            .orElse(null);
    if (read == null) {
      return;
    }
    var log = new ChangeLog();
    log.setMenuId(menu.getId());
    log.setMenuQueryId(read.getId());
    log.setUsername(actor);
    log.setBindValues(Map.of("netcopy", actor, "inserted", inserted, "updated", updated));
    log.setAffectedRows(inserted + updated);
    changeLogRepository.save(log);
  }

  private static Result failAll(String path, String reason) {
    return new Result(List.of(new ItemResult("MENU", path, Status.FAIL, List.of(), reason)), false);
  }

  private static String messageOf(RuntimeException e) {
    var message =
        e instanceof org.springframework.dao.DataAccessException dae
            ? dae.getMostSpecificCause().getMessage()
            : e.getMessage();
    return message == null
        ? e.getClass().getSimpleName()
        : message.lines().findFirst().orElse(message);
  }
}

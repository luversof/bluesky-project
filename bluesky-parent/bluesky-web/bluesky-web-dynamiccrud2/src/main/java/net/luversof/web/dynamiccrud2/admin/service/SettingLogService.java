package net.luversof.web.dynamiccrud2.admin.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.DbField;
import net.luversof.web.dynamiccrud2.domain.MainMenu;
import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.domain.MenuQuery;
import net.luversof.web.dynamiccrud2.domain.Project;
import net.luversof.web.dynamiccrud2.domain.SearchSettings;
import net.luversof.web.dynamiccrud2.domain.SettingLog;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Action;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Target;
import net.luversof.web.dynamiccrud2.repository.DbTableRepository;
import net.luversof.web.dynamiccrud2.repository.MainMenuRepository;
import net.luversof.web.dynamiccrud2.repository.MenuRepository;
import net.luversof.web.dynamiccrud2.repository.ProjectRepository;
import net.luversof.web.dynamiccrud2.repository.SettingLogRepository;

/**
 * 설정 변경 이력(SettingLog): 관리 화면의 저장 · 지우기 · 순서 바꾸기마다 "누가 · 언제 · 무엇을 · 이전 → 이후" 를 남기고 조회한다. 사용 화면의 데이터
 * 변경 이력(ChangeLog, {@link ChangeLogService})과는 따로 저장한다.
 *
 * <p>값은 스냅숏(항목 → 문자열)으로 남기며, 바뀐 항목이 없으면 남기지 않는다. 남기기에 실패해도(테이블이 아직 없는 등) 설정 저장은 그대로 둔다.
 */
@Service
public class SettingLogService {

  private static final Logger LOG = LoggerFactory.getLogger(SettingLogService.class);

  public static final int PAGE_SIZE = 20;

  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final SettingLogRepository settingLogRepository;
  private final MenuRepository menuRepository;
  private final MainMenuRepository mainMenuRepository;
  private final ProjectRepository projectRepository;
  private final DbTableRepository dbTableRepository;

  public SettingLogService(
      SettingLogRepository settingLogRepository,
      MenuRepository menuRepository,
      MainMenuRepository mainMenuRepository,
      ProjectRepository projectRepository,
      DbTableRepository dbTableRepository) {
    this.settingLogRepository = settingLogRepository;
    this.menuRepository = menuRepository;
    this.mainMenuRepository = mainMenuRepository;
    this.projectRepository = projectRepository;
    this.dbTableRepository = dbTableRepository;
  }

  // ---- 남기기 ----

  /**
   * 설정 변경 하나를 남긴다.
   *
   * @param before 바꾸기 전 스냅숏(만들기는 null)
   * @param after 바꾼 뒤 스냅숏(지우기는 null)
   * @param projectId 걸러 볼 프로젝트(모르면 null - menuId 가 있으면 메뉴의 프로젝트로 채운다)
   * @param menuId 걸러 볼 메뉴(없으면 null)
   */
  public void record(
      Target target,
      Action action,
      UUID targetId,
      String targetName,
      UUID projectId,
      UUID menuId,
      Map<String, String> before,
      Map<String, String> after) {
    var changes = diff(before, after);
    // 바뀐 게 없는 저장 · 같은 자리에 놓은 끌기는 남기지 않는다(순서는 이전 순서와 비교 - 2026-11-24 부터 이전 순서도 남긴다)
    if (changes.isEmpty() && (action == Action.UPDATE || action == Action.REORDER)) {
      return;
    }
    try {
      var log = new SettingLog();
      log.setTarget(target);
      log.setAction(action);
      log.setTargetId(targetId);
      log.setTargetName(targetName);
      log.setMenuId(menuId);
      log.setProjectId(projectId != null ? projectId : projectOf(menuId));
      log.setUsername(currentUsername());
      log.setChanges(new LinkedHashMap<>(changes));
      settingLogRepository.save(log);
    } catch (RuntimeException e) {
      LOG.error(
          "[SETTING_LOG_FAILED] target={} action={} id={} name={} changes={}",
          target,
          action,
          targetId,
          targetName,
          changes,
          e);
    }
  }

  /** 바뀐 항목만 {항목: {before, after}} (항목 순서는 스냅숏 순서) */
  static Map<String, Map<String, String>> diff(
      Map<String, String> before, Map<String, String> after) {
    var keys = new LinkedHashSet<String>();
    if (before != null) {
      keys.addAll(before.keySet());
    }
    if (after != null) {
      keys.addAll(after.keySet());
    }
    var result = new LinkedHashMap<String, Map<String, String>>();
    for (var key : keys) {
      var old = before == null ? null : before.get(key);
      var now = after == null ? null : after.get(key);
      if (!Objects.equals(old, now)) {
        var change = new LinkedHashMap<String, String>();
        change.put("before", old);
        change.put("after", now);
        result.put(key, change);
      }
    }
    return result;
  }

  private UUID projectOf(UUID menuId) {
    if (menuId == null) {
      return null;
    }
    return menuRepository
        .findById(menuId)
        .flatMap(menu -> mainMenuRepository.findById(menu.getMainMenuId()))
        .map(MainMenu::getProjectId)
        .orElse(null);
  }

  private static String currentUsername() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication == null ? "unknown" : authentication.getName();
  }

  // ---- 스냅숏(항목 이름은 메시지 키 setting.field.* 의 끝부분) ----

  public static Map<String, String> snapshot(Project project) {
    var map = new LinkedHashMap<String, String>();
    map.put("name", project.getName());
    map.put("code", project.getCode());
    map.put("enableDisplay", String.valueOf(project.isEnableDisplay()));
    return map;
  }

  public static Map<String, String> snapshot(MainMenu mainMenu) {
    var map = new LinkedHashMap<String, String>();
    map.put("name", mainMenu.getName());
    map.put("code", mainMenu.getCode());
    map.put("enableDisplay", String.valueOf(mainMenu.isEnableDisplay()));
    return map;
  }

  public static Map<String, String> snapshot(Menu menu) {
    var map = new LinkedHashMap<String, String>();
    map.put("name", menu.getName());
    map.put("code", menu.getCode());
    map.put("authority", menu.getAuthority());
    map.put("pageSize", String.valueOf(menu.getPageSize()));
    map.put("enableDisplay", String.valueOf(menu.isEnableDisplay()));
    map.put("enableExcel", String.valueOf(menu.isEnableExcel()));
    map.put("listHidden", menu.getListHidden());
    return map;
  }

  public static Map<String, String> snapshot(MenuQuery query) {
    var map = new LinkedHashMap<String, String>();
    map.put("kind", query.getKind() == null ? null : query.getKind().name());
    map.put("name", query.getName());
    map.put("authority", query.getAuthority());
    map.put("queryText", query.getQueryText());
    map.put(
        "paramSettings",
        query.getParamSettings() == null ? null : canonical(query.getParamSettings()));
    return map;
  }

  /** 맵을 키 순서로 글자로(HashMap 순서 차이로 안 바뀐 설정이 바뀐 것처럼 남지 않게, 안쪽 맵까지) */
  static String canonical(Object value) {
    if (value instanceof Map<?, ?> map) {
      var sorted = new java.util.TreeMap<String, String>();
      map.forEach((k, v) -> sorted.put(String.valueOf(k), canonical(v)));
      return sorted.toString();
    }
    return String.valueOf(value);
  }

  public static Map<String, String> snapshot(SearchSettings settings) {
    var map = new LinkedHashMap<String, String>();
    map.put(
        "searchFields",
        String.join(
            ", ",
            settings.fields().stream()
                // 고르기 방식은 입력(기본)이 아닐 때만 - 예전 이력과 같은 모양을 지킨다
                .map(f ->
                    f.label()
                        + "("
                        + f.operator().name()
                        + (f.pick() == null
                                || f.pick()
                                    == net.luversof.web.dynamiccrud2.domain.SearchSettings.Pick
                                        .INPUT
                            ? ""
                            : ", " + f.pick().name())
                        + (f.required() ? ", REQUIRED" : "")
                        + ")")
                .toList()));
    // 검색용 값 목록(CUSTOM)은 칸마다 한 줄 - 어떤 값을 넣고 뺐는지 전후 비교로 보인다
    settings.fields().stream()
        .filter(f -> f.values() != null)
        .forEach(f -> map.put("searchValues." + f.label(), f.values()));
    map.put("keyword", String.join(", ", settings.keyword()));
    return map;
  }

  public static Map<String, String> snapshot(DbField field) {
    var map = new LinkedHashMap<String, String>();
    map.put("label", field.getLabel());
    map.put("inputType", field.getInputType() == null ? null : field.getInputType().name());
    map.put(
        "maxLength", field.getMaxLength() == null ? null : String.valueOf(field.getMaxLength()));
    map.put("sortable", String.valueOf(field.isSortable()));
    map.put("updatable", String.valueOf(field.isUpdatable()));
    map.put("valueOptions", field.getValueOptions());
    map.put("dateFormat", field.getDateFormat());
    map.put("placeholder", field.getPlaceholder());
    map.put("help", field.getHelp());
    return map;
  }

  /**
   * DB 다시 읽기 전 · 후 비교용: DB 에 있는 컬럼마다 column.{이름} = 타입(+ auto_increment). 새 컬럼은 이전 값이 비고, DB 에서 사라진
   * 컬럼은 이후 값이 빈다(diff 가 추가 · 삭제 · 타입 변경을 그대로 보여 준다). 가상 필드는 DB 컬럼이 아니라 뺀다
   */
  public static Map<String, String> columns(java.util.Collection<DbField> fields) {
    var map = new LinkedHashMap<String, String>();
    fields.stream()
        .filter(field -> !field.isVirtual() && !field.isMissingInDb())
        .sorted(java.util.Comparator.comparing(DbField::getColumnName))
        .forEach(field ->
            map.put(
                "column." + field.getColumnName(),
                field.getDataType() + (field.isAutoIncrement() ? " auto_increment" : "")));
    return map;
  }

  /** 순서 바꾸기: 바뀐 순서를 이름 목록으로 */
  public static Map<String, String> order(List<String> names) {
    var map = new LinkedHashMap<String, String>();
    map.put("order", String.join(", ", names));
    return map;
  }

  // ---- 조회 ----

  /**
   * 거르기(빈 목록 = 안 거름, 여러 개면 그중 하나 - DMT2 12-03). targets = SettingLog.Target 이름. from · to 는 그날 포함
   */
  public record Filter(List<String> usernames, List<String> targets, LocalDate from, LocalDate to) {
    public Filter {
      usernames = picked(usernames);
      targets = picked(targets);
    }

    /** 고른 값들: 빈 칸 · 겹침을 뺀다(null = 없음) */
    static List<String> picked(List<String> values) {
      return values == null
          ? List.of()
          : values.stream()
              .filter(v -> v != null && !v.isBlank())
              .map(String::strip)
              .distinct()
              .toList();
    }
  }

  /** 항목 하나의 이전 → 이후(이름은 지금 언어) */
  public record Change(String label, String before, String after) {}

  public record Row(
      String time,
      String username,
      Target target,
      String targetName,
      /** 대상의 관리 화면(지운 대상 · 순서 바꾸기는 null) */
      String targetUrl,
      Action action,
      List<Change> changes) {}

  public record HistoryPage(
      List<Row> rows, long total, int page, int lastPage, List<String> usernames) {}

  /** 메뉴 범위(메뉴 · 쿼리 · 검색 + 그 메뉴 테이블의 필드), 프로젝트 범위(menu 가 null), 전체(둘 다 null - 프로젝트 순서 등 포함) */
  public HistoryPage page(Menu menu, UUID projectId, Filter filter, int page) {
    return page(
        menu == null ? null : menu.getId(),
        menu == null ? null : menu.getDbTableId(),
        menu == null ? projectId : null,
        filter,
        page);
  }

  /** 테이블 범위(테이블 필드 화면): 그 테이블 필드 변경만 - 필드 화면에서 고친 것 · DB 다시 읽기 */
  public HistoryPage tablePage(UUID tableId, Filter filter, int page) {
    return page(null, tableId, null, filter, page);
  }

  private HistoryPage page(UUID menuId, UUID tableId, UUID scopeProject, Filter filter, int page) {
    var zone = ZoneId.systemDefault();
    Instant from = filter.from() == null ? null : filter.from().atStartOfDay(zone).toInstant();
    Instant to =
        filter.to() == null ? null : filter.to().plusDays(1).atStartOfDay(zone).toInstant();
    var total =
        settingLogRepository.countSearch(
            menuId, tableId, scopeProject, filter.usernames(), filter.targets(), from, to);
    var lastPage = total <= 0 ? 0 : (int) ((total - 1) / PAGE_SIZE);
    var current = Math.min(Math.max(page, 0), lastPage);
    var rows = new ArrayList<Row>();
    for (var log :
        settingLogRepository.search(
            menuId,
            tableId,
            scopeProject,
            filter.usernames(),
            filter.targets(),
            from,
            to,
            PAGE_SIZE,
            (long) current * PAGE_SIZE)) {
      rows.add(
          new Row(
              log.getCreatedDate() == null
                  ? "-"
                  : TIME.format(LocalDateTime.ofInstant(log.getCreatedDate(), zone)),
              log.getUsername(),
              log.getTarget(),
              log.getTargetName(),
              urlOf(log),
              log.getAction(),
              changesOf(log)));
    }
    return new HistoryPage(
        rows,
        total,
        current,
        lastPage,
        settingLogRepository.findUsernames(menuId, tableId, scopeProject));
  }

  /** 이력의 대상 → 지금 그 대상을 고치는 관리 화면(DMT2 a28aac9). 지금 없는 대상이면 null - 없는 id 로 열면 오류 화면이 난다 */
  private String urlOf(SettingLog log) {
    var id = log.getTargetId();
    if (id == null || log.getAction() == Action.DELETE) {
      return null;
    }
    return switch (log.getTarget()) {
      case PROJECT -> projectRepository.existsById(id) ? "/admin?project=" + id : null;
      case MAIN_MENU ->
          mainMenuRepository
              .findById(id)
              .map(m -> "/admin?project=" + m.getProjectId() + "#mm-" + id)
              .orElse(null);
      case MENU, SEARCH -> menuRepository.existsById(id) ? "/admin/menu/" + id : null;
      case QUERY ->
          log.getMenuId() == null
              ? null
              : menuRepository
                  .findById(log.getMenuId())
                  .filter(m -> m.getQueries().stream().anyMatch(q -> id.equals(q.getId())))
                  .map(m -> "/admin/menu/" + m.getId() + "/query/" + id)
                  .orElse(null);
      case FIELD -> dbTableRepository.existsById(id) ? "/admin/table/" + id : null;
    };
  }

  @SuppressWarnings("unchecked")
  static List<Change> changesOf(SettingLog log) {
    var result = new ArrayList<Change>();
    if (log.getChanges() == null) {
      return result;
    }
    log.getChanges()
        .forEach((key, value) -> {
          if (value instanceof Map<?, ?> map) {
            var m = (Map<String, Object>) map;
            result.add(new Change(labelOf(key), text(m.get("before")), text(m.get("after"))));
          }
        });
    return result;
  }

  private static String labelOf(String key) {
    if (key.startsWith("searchValues.")) {
      return Msg.t("setting.field.searchValues", key.substring("searchValues.".length()));
    }
    if (key.startsWith("column.")) {
      return Msg.t("setting.field.column", key.substring("column.".length()));
    }
    try {
      return Msg.t("setting.field." + key);
    } catch (RuntimeException e) {
      return key;
    }
  }

  private static String text(Object value) {
    return value == null ? null : String.valueOf(value);
  }
}

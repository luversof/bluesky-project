package net.luversof.web.dynamiccrud2.admin.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.github.luversof.boot.exception.BlueskyException;
import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver;
import net.luversof.web.dynamiccrud2.adapter.QueryErrorCode;
import net.luversof.web.dynamiccrud2.adapter.TableRef;
import net.luversof.web.dynamiccrud2.admin.service.ChangeLogService;
import net.luversof.web.dynamiccrud2.admin.service.FieldService;
import net.luversof.web.dynamiccrud2.admin.service.MenuService;
import net.luversof.web.dynamiccrud2.admin.service.QueryService;
import net.luversof.web.dynamiccrud2.admin.service.SearchService;
import net.luversof.web.dynamiccrud2.admin.service.SettingLogService;
import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.connection.ConnectionNameService;
import net.luversof.web.dynamiccrud2.domain.InputType;
import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.domain.MenuQuery;
import net.luversof.web.dynamiccrud2.domain.ParamSetting;
import net.luversof.web.dynamiccrud2.domain.ParamSetting.Role;
import net.luversof.web.dynamiccrud2.domain.QueryKind;
import net.luversof.web.dynamiccrud2.domain.SearchOperator;

/** 설정 화면. 경로 전체가 ROLE_ADMIN 전용(AdminAccessInterceptor). */
@Controller
@RequestMapping("/admin")
public class AdminController {

  private static final org.slf4j.Logger LOG =
      org.slf4j.LoggerFactory.getLogger(AdminController.class);

  private static final String HX_REQUEST = "HX-Request";

  private static final String REDIRECT_INDEX = "redirect:/admin";

  private final MenuService menuService;
  private final QueryService queryService;
  private final FieldService fieldService;
  private final ConnectionNameService connectionNameService;
  private final DatabaseAdapterResolver resolver;
  private final SearchService searchService;
  private final ChangeLogService changeLogService;
  private final SettingLogService settingLogService;
  private final net.luversof.web.dynamiccrud2.menu.service.MenuPageService useService;
  private final net.luversof.web.dynamiccrud2.config.Dynamiccrud2Properties properties;

  public AdminController(
      MenuService menuService,
      QueryService queryService,
      FieldService fieldService,
      ConnectionNameService connectionNameService,
      DatabaseAdapterResolver resolver,
      SearchService searchService,
      ChangeLogService changeLogService,
      SettingLogService settingLogService,
      net.luversof.web.dynamiccrud2.menu.service.MenuPageService useService,
      net.luversof.web.dynamiccrud2.config.Dynamiccrud2Properties properties) {
    this.menuService = menuService;
    this.queryService = queryService;
    this.fieldService = fieldService;
    this.connectionNameService = connectionNameService;
    this.resolver = resolver;
    this.searchService = searchService;
    this.changeLogService = changeLogService;
    this.settingLogService = settingLogService;
    this.useService = useService;
    this.properties = properties;
  }

  // ---- Project · MainMenu ----

  /** 왼쪽 프로젝트 목록 + 오른쪽 고른 프로젝트 상세. 고르지 않았거나 없는 id 면 첫 프로젝트 */
  @GetMapping
  public String index(@RequestParam(required = false) UUID project, Model model) {
    var tree = menuService.tree();
    model.addAttribute("tree", tree);
    model.addAttribute(
        "selected",
        tree.stream()
            .filter(node -> node.project().getId().equals(project))
            .findFirst()
            .orElse(tree.isEmpty() ? null : tree.getFirst()));
    return "admin/index";
  }

  @PostMapping("/project")
  public String saveProject(
      @RequestParam(required = false) UUID id,
      @RequestParam String code,
      @RequestParam String name,
      RedirectAttributes redirect) {
    try {
      return redirectToProject(menuService.saveProject(id, code, name).getId());
    } catch (BlueskyException e) {
      redirect.addFlashAttribute("error", messageOf(e));
      return id == null ? REDIRECT_INDEX : redirectToProject(id);
    }
  }

  /** 드래그 앤 드롭 · 키보드로 바꾼 순서(fetch). 응답 본문 없음 */
  @PostMapping("/project/order")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reorderProjects(@RequestParam List<UUID> ids) {
    menuService.reorderProjects(ids);
  }

  @PostMapping("/project/{projectId}/mainMenu/order")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reorderMainMenus(@PathVariable UUID projectId, @RequestParam List<UUID> ids) {
    menuService.reorderMainMenus(projectId, ids);
  }

  /** 메뉴 순서 + 다른 메인 메뉴에서 끌어 온 메뉴 옮기기. 주소 이름이 겹치는 등 막히면 409 + 사유 글자(js/reorder.js 가 알린다) */
  @PostMapping("/mainMenu/{mainMenuId}/menu/order")
  public org.springframework.http.ResponseEntity<String> reorderMenus(
      @PathVariable UUID mainMenuId, @RequestParam List<UUID> ids) {
    try {
      menuService.reorderMenus(mainMenuId, ids);
      return org.springframework.http.ResponseEntity.noContent().build();
    } catch (BlueskyException e) {
      return org.springframework.http.ResponseEntity.status(HttpStatus.CONFLICT)
          .contentType(org.springframework.http.MediaType.TEXT_PLAIN)
          .body(messageOf(e));
    }
  }

  @PostMapping("/project/{id}/delete")
  public String deleteProject(@PathVariable UUID id, RedirectAttributes redirect) {
    return run(redirect, REDIRECT_INDEX, () -> menuService.deleteProject(id));
  }

  @PostMapping("/project/{projectId}/mainMenu")
  public String saveMainMenu(
      @PathVariable UUID projectId,
      @RequestParam(required = false) UUID id,
      @RequestParam String code,
      @RequestParam String name,
      RedirectAttributes redirect) {
    return run(
        redirect,
        redirectToProject(projectId),
        () -> menuService.saveMainMenu(id, projectId, code, name));
  }

  /** back: 왼쪽 프로젝트 목록에서 누르면 보던 프로젝트로 돌아간다(없으면 그 프로젝트) */
  @PostMapping("/project/{id}/display")
  public String projectDisplay(
      @PathVariable UUID id,
      @RequestParam boolean display,
      @RequestParam(required = false) UUID back,
      @RequestHeader(value = "HX-Request", required = false) String htmx,
      Model model) {
    menuService.setProjectDisplay(id, display);
    if (htmx != null) {
      return displayToggle(
          model,
          "/admin/project/" + id + "/display",
          menuService.getProject(id).getName(),
          display,
          back,
          false);
    }
    return redirectToProject(back == null ? id : back);
  }

  @PostMapping("/mainMenu/{id}/display")
  public String mainMenuDisplay(
      @PathVariable UUID id,
      @RequestParam boolean display,
      @RequestHeader(value = "HX-Request", required = false) String htmx,
      Model model) {
    menuService.setMainMenuDisplay(id, display);
    var mainMenu = menuService.getMainMenu(id);
    if (htmx != null) {
      return displayToggle(
          model, "/admin/mainMenu/" + id + "/display", mainMenu.getName(), display, null, false);
    }
    return redirectToProject(mainMenu.getProjectId());
  }

  /** 프로젝트 관리 트리의 메뉴 줄 눈 아이콘(메뉴 설정 화면의 "메뉴 목록에 표시" 와 같은 값) */
  @PostMapping("/menu/{id}/display")
  public String menuDisplay(
      @PathVariable UUID id,
      @RequestParam boolean display,
      @RequestHeader(value = "HX-Request", required = false) String htmx,
      Model model) {
    var menu = menuService.setMenuDisplay(id, display);
    if (htmx != null) {
      return displayToggle(
          model, "/admin/menu/" + id + "/display", menu.getName(), display, null, true);
    }
    return redirectToProject(menuService.getMainMenu(menu.getMainMenuId()).getProjectId());
  }

  /**
   * 눈 아이콘만 다시 그린다(htmx, _components/displayToggle). 화면을 새로 그리면 누르던 줄의 마우스 오버가 풀려 양옆 아이콘이 사라졌다(DMT2
   * dcad9c9) - 줄은 그대로 두고 눈만 바꾼다
   */
  private static String displayToggle(
      Model model, String action, String name, boolean shown, UUID back, boolean menu) {
    model.addAttribute("action", action);
    model.addAttribute("name", name);
    model.addAttribute("shown", shown);
    model.addAttribute("back", back == null ? null : back.toString());
    model.addAttribute("menu", menu);
    return "_components/displayToggle";
  }

  @PostMapping("/mainMenu/{id}/delete")
  public String deleteMainMenu(@PathVariable UUID id, RedirectAttributes redirect) {
    var projectId = menuService.getMainMenu(id).getProjectId();
    return run(redirect, redirectToProject(projectId), () -> menuService.deleteMainMenu(id));
  }

  // ---- 메뉴 등록 ----

  /** connection 검색 후보(htmx, combobox 목록의 li) */
  @GetMapping("/connection/search")
  public String connectionOptions(@RequestParam(defaultValue = "") String keyword, Model model) {
    model.addAttribute("names", connectionNameService.searchWithSource(keyword));
    return "admin/connectionOptions";
  }

  /** connection 을 고르면 테이블 후보를 채운다(htmx, combobox 목록의 li). 값은 catalog|schema|name. 없는 이름이면 안내 한 줄 */
  @GetMapping("/connection/tables")
  public String tableOptions(@RequestParam(defaultValue = "") String connectionName, Model model) {
    String error = null;
    var tables = java.util.List.<TableRef>of();
    if (connectionName.isBlank()) {
      error = Msg.t("admin.menuCreate.connFirst");
    } else {
      try {
        tables = resolver.resolve(connectionName.strip()).listTables();
      } catch (BlueskyException e) {
        error = messageOf(e);
      } catch (org.springframework.dao.DataAccessException | com.mongodb.MongoException e) {
        // 서버에 닿지 않음 · 계정 거부 등: 오류 화면(500) 대신 목록 자리에 안내 한 줄, 원인은 로그에(DMT2 UDP-6560 과 같게)
        LOG.warn("connection {} unavailable: {}", connectionName, e.getMessage());
        error = Msg.t("admin.menuCreate.connFailed", connectionName.strip());
      }
    }
    model.addAttribute("tables", tables);
    model.addAttribute("error", error);
    return "admin/tableOptions";
  }

  @PostMapping("/mainMenu/{mainMenuId}/menu")
  public String createMenu(
      @PathVariable UUID mainMenuId,
      @RequestParam String code,
      @RequestParam String name,
      @RequestParam String connectionName,
      @RequestParam String table,
      RedirectAttributes redirect) {
    // 관리 화면 메인 메뉴 아래 폼에서 온다. 성공 · 실패 모두 그 프로젝트 관리 화면으로(실패면 사유)
    var projectPage = redirectToProject(menuService.getMainMenu(mainMenuId).getProjectId());
    var parts = table.split("\\|", -1);
    if (parts.length != 3 || parts[2].isBlank()) {
      redirect.addFlashAttribute("error", Msg.t("admin.menuCreate.tableFromList"));
      return projectPage;
    }
    var ref = new TableRef(emptyToNull(parts[0]), emptyToNull(parts[1]), parts[2]);
    try {
      // 만들면 관리 화면에 머문다(만든 메뉴가 목록에 보인다). 검색 · 작업 설정은 메뉴 이름을 눌러 메뉴 설정 화면에서
      menuService.createMenu(mainMenuId, code, name, connectionName, ref);
      return projectPage;
    } catch (BlueskyException e) {
      redirect.addFlashAttribute("error", messageOf(e));
      return projectPage;
    } catch (org.springframework.dao.DataAccessResourceFailureException
        | com.mongodb.MongoException e) {
      // 테이블 컬럼을 읽다 연결이 끊김 · 계정 거부: 오류 화면 대신 관리 화면 안내, 원인은 로그에.
      // 설정 DB 오류(다른 DataAccessException)는 대상 연결 탓이 아니라 여기서 잡지 않는다
      LOG.warn("connection {} unavailable: {}", connectionName, e.getMessage());
      redirect.addFlashAttribute(
          "error", Msg.t("admin.menuCreate.connFailed", connectionName.strip()));
      return projectPage;
    }
  }

  // ---- 메뉴 ----

  @GetMapping("/menu/{id}")
  public String menu(@PathVariable UUID id, Model model) {
    var menu = menuService.getMenu(id);
    model.addAttribute("menu", menu);
    var mainMenu = menuService.getMainMenu(menu.getMainMenuId());
    model.addAttribute("projectId", mainMenu.getProjectId());
    // 화면 제목: 어느 프로젝트 · 메인 메뉴의 메뉴인지(사용자 요청 11-24 - 메뉴 이름만으로는 같은 이름 메뉴를 가리기 어렵다)
    model.addAttribute(
        "menuPath",
        menuService.getProject(mainMenu.getProjectId()).getName()
            + " › "
            + mainMenu.getName()
            + " › "
            + menu.getName());
    var dbTable = fieldService.get(menu.getDbTableId());
    model.addAttribute("dbTable", dbTable);
    addSource(model, dbTable);
    var crumbs = pathTo(menu, false);
    model.addAttribute("breadcrumb", crumbs);
    model.addAttribute("search", searchService.setup(menu));
    // 목록에서 숨길 칸 후보. connection 을 못 열면 그 부분만 뺀다
    try {
      model.addAttribute("listColumns", useService.listColumns(id));
      model.addAttribute(
          "columnsReorderable",
          menu.getQueries().stream()
              .filter(q -> q.getKind() == QueryKind.READ)
              .anyMatch(q ->
                  net.luversof.web.dynamiccrud2.adapter.jdbc.SelectColumns.reorderable(
                      q.getQueryText())));
    } catch (RuntimeException e) {
      model.addAttribute("listColumns", List.of());
    }
    model.addAttribute(
        "queries",
        menu.getQueries().stream()
            .sorted(
                java.util.Comparator.comparing(MenuQuery::getKind)
                    .thenComparing(MenuQuery::getDisplayOrder)
                    .thenComparing(MenuQuery::getName))
            .toList());
    // JSON 호출 설명(사용 화면 주소 + 파라미터). connection 을 못 열면 설명만 빼고 화면은 그대로
    model.addAttribute(
        "apiBase",
        net.luversof.web.dynamiccrud2.menu.service.MenuPageService.MenuPath.url(
            menuService.getProject(mainMenu.getProjectId()), mainMenu, menu));
    try {
      model.addAttribute("apiCalls", useService.apiDoc(id));
    } catch (RuntimeException e) {
      model.addAttribute("apiCalls", List.of());
    }
    return "admin/menu";
  }

  /** 데이터 출처 줄의 DB 종류와 대상 이름(테이블 · 컬렉션). connection 을 못 열면(설정에서 빠짐 등) 화면은 그대로 보이게 사유만, 대상 이름은 테이블 */
  private void addSource(Model model, net.luversof.web.dynamiccrud2.domain.DbTable dbTable) {
    String databaseType;
    String targetNoun;
    try {
      var adapter = resolver.resolve(dbTable.getConnectionName());
      databaseType = adapter.databaseType();
      targetNoun = adapter.targetNoun();
    } catch (RuntimeException e) {
      databaseType = Msg.t("source.dbType.unknown");
      targetNoun = Msg.t("target.table");
    }
    model.addAttribute("databaseType", databaseType);
    model.addAttribute("targetNoun", targetNoun);
  }

  /**
   * 위치 표시는 화면 단계(프로젝트 관리 › 메뉴 관리 › 테이블 필드 관리 · 쿼리 추가)로 보인다(사용자 결정 - 프로젝트 · 메인 메뉴 이름 단계는 화면이 아니라
   * 헷갈렸다). 프로젝트 관리 링크는 그 메뉴의 프로젝트를 고른 상태로, withMenuLink 면 메뉴 관리도 링크
   */
  private List<Crumb> pathTo(Menu menu, boolean withMenuLink) {
    var projectId = menuService.getMainMenu(menu.getMainMenuId()).getProjectId();
    var crumbs = new java.util.ArrayList<Crumb>();
    crumbs.add(new Crumb(Msg.t("admin.index.title"), "/admin?project=" + projectId));
    crumbs.add(
        new Crumb(Msg.t("breadcrumb.menu"), withMenuLink ? "/admin/menu/" + menu.getId() : null));
    return crumbs;
  }

  /**
   * 메뉴 변경 이력. tab=settings(기본 - 메뉴 관리에서 왔으니 설정 이력이 먼저, 사용자 결정 11-24): 관리 화면에서 바꾼 이 메뉴의
   * 설정(SettingLog: 메뉴 · 쿼리 · 검색 + 이 메뉴 테이블의 필드, 사용자 · 대상 · 기간). tab=data: 사용 화면에서 실행한 입력 · 수정 ·
   * 삭제(ChangeLog, 사용자 · 쿼리 · 기간)
   */
  @GetMapping("/menu/{id}/history")
  public String history(
      @PathVariable UUID id,
      @RequestParam(defaultValue = "settings") String tab,
      @RequestParam(required = false) List<String> user,
      @RequestParam(required = false) List<UUID> query,
      @RequestParam(required = false) List<String> target,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      Model model) {
    var menu = menuService.getMenu(id);
    var settingsTab = !"data".equals(tab);
    model.addAttribute("menu", menu);
    model.addAttribute("settingsTab", settingsTab);
    // 탭 이름 "테이블 데이터 변경" / "컬렉션 데이터 변경"
    addSource(model, fieldService.get(menu.getDbTableId()));
    var params = new LinkedHashMap<String, Object>();
    params.put("tab", settingsTab ? null : "data");
    params.put("user", user);
    params.put("from", from);
    params.put("to", to);
    if (settingsTab) {
      var filter = new SettingLogService.Filter(user, target, from, to);
      model.addAttribute("settingFilter", filter);
      model.addAttribute("settings", settingLogService.page(menu, null, filter, page));
      params.put("target", target);
    } else {
      var filter = new ChangeLogService.Filter(user, query, from, to);
      model.addAttribute("filter", filter);
      model.addAttribute("history", changeLogService.page(menu, filter, page));
      params.put("query", query);
    }
    // 쪽 넘김 주소는 탭 · 거르기 조건을 그대로 잇는다
    model.addAttribute(
        "pageUrl", "/admin/menu/" + id + "/history?" + queryString(params) + "page=");
    var crumbs = pathTo(menu, true);
    crumbs.add(new Crumb(Msg.t("admin.history.title"), null));
    model.addAttribute("breadcrumb", crumbs);
    return "admin/history";
  }

  /** 데이터 변경 되돌리기(데이터 변경 탭 줄의 "되돌리기"). 결과는 데이터 변경 탭 위 알림(MenuPageService.revert) */
  @PostMapping("/menu/{id}/history/{logId}/revert")
  public String revertChange(
      @PathVariable UUID id, @PathVariable UUID logId, RedirectAttributes redirect) {
    try {
      redirect.addFlashAttribute("notice", Msg.t("menu.revert.done", useService.revert(id, logId)));
    } catch (IllegalArgumentException e) {
      redirect.addFlashAttribute("error", e.getMessage());
    } catch (org.springframework.dao.DataAccessException e) {
      var message = e.getMostSpecificCause().getMessage();
      redirect.addFlashAttribute(
          "error",
          Msg.t(
              "menu.action.failed",
              message == null ? "" : message.lines().findFirst().orElse(message)));
    } catch (BlueskyException e) {
      redirect.addFlashAttribute("error", messageOf(e));
    }
    return "redirect:/admin/menu/" + id + "/history?tab=data";
  }

  /** 프로젝트 설정 변경 이력: 프로젝트 · 메인 메뉴 · 그 아래 메뉴(지운 메뉴 포함) · 쿼리 · 검색 설정 */
  /** 전체 설정 변경 이력(프로젝트 관리 왼쪽 목록 아래 링크): 모든 프로젝트 + 어느 프로젝트에도 속하지 않는 변경(프로젝트 순서 등) */
  @GetMapping("/history")
  public String allHistory(
      @RequestParam(required = false) List<String> user,
      @RequestParam(required = false) List<String> target,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      Model model) {
    var filter = new SettingLogService.Filter(user, target, from, to);
    model.addAttribute("settingFilter", filter);
    model.addAttribute("settings", settingLogService.page(null, null, filter, page));
    var params = new LinkedHashMap<String, Object>();
    params.put("user", user);
    params.put("target", target);
    params.put("from", from);
    params.put("to", to);
    model.addAttribute("pageUrl", "/admin/history?" + queryString(params) + "page=");
    model.addAttribute(
        "breadcrumb",
        List.of(
            new Crumb(Msg.t("admin.index.title"), "/admin"),
            new Crumb(Msg.t("admin.history.allTitle"), null)));
    return "admin/allHistory";
  }

  @GetMapping("/project/{id}/history")
  public String projectHistory(
      @PathVariable UUID id,
      @RequestParam(required = false) List<String> user,
      @RequestParam(required = false) List<String> target,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      Model model) {
    var project = menuService.getProject(id);
    var filter = new SettingLogService.Filter(user, target, from, to);
    model.addAttribute("project", project);
    model.addAttribute("settingFilter", filter);
    model.addAttribute("settings", settingLogService.page(null, id, filter, page));
    var params = new LinkedHashMap<String, Object>();
    params.put("user", user);
    params.put("target", target);
    params.put("from", from);
    params.put("to", to);
    model.addAttribute(
        "pageUrl", "/admin/project/" + id + "/history?" + queryString(params) + "page=");
    model.addAttribute(
        "breadcrumb",
        List.of(
            new Crumb(Msg.t("admin.index.title"), "/admin?project=" + id),
            new Crumb(Msg.t("admin.history.settingsTitle"), null)));
    return "admin/projectHistory";
  }

  /** 테이블 필드 변경 이력(필드 화면 제목 줄): 필드 화면에서 고친 것 · DB 다시 읽기로 바뀐 컬럼. menu 는 들어온 메뉴(돌아가는 길) */
  @GetMapping("/table/{id}/history")
  public String tableHistory(
      @PathVariable UUID id,
      @RequestParam(required = false) UUID menu,
      @RequestParam(required = false) List<String> user,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      Model model) {
    var dbTable = fieldService.get(id);
    var filter = new SettingLogService.Filter(user, null, from, to);
    model.addAttribute("dbTable", dbTable);
    model.addAttribute("menuId", menu);
    model.addAttribute("settingFilter", filter);
    model.addAttribute("settings", settingLogService.tablePage(id, filter, page));
    var params = new LinkedHashMap<String, Object>();
    params.put("menu", menu);
    params.put("user", user);
    params.put("from", from);
    params.put("to", to);
    model.addAttribute(
        "pageUrl", "/admin/table/" + id + "/history?" + queryString(params) + "page=");
    var crumbs = new java.util.ArrayList<Crumb>();
    if (menu != null) {
      crumbs.addAll(pathTo(menuService.getMenu(menu), true));
    } else {
      crumbs.add(new Crumb(Msg.t("admin.index.title"), "/admin"));
    }
    crumbs.add(
        new Crumb(
            Msg.t("admin.table.name", Msg.t("target.table")),
            "/admin/table/" + id + (menu == null ? "" : "?menu=" + menu)));
    crumbs.add(new Crumb(Msg.t("admin.history.title"), null));
    model.addAttribute("breadcrumb", crumbs);
    return "admin/tableHistory";
  }

  /** 값이 있는 것만 이름=값& 로(값은 URL 인코딩) */
  private static String queryString(Map<String, Object> params) {
    var result = new StringBuilder();
    // 여러 개 고른 거르기(사용자 · 대상 · 작업)는 같은 이름을 되풀이한다(user=a&user=b)
    params.forEach((name, value) -> {
      for (var one :
          value instanceof java.util.Collection<?> values
              ? values
              : java.util.Collections.singletonList(value)) {
        if (one != null && !one.toString().isBlank()) {
          result
              .append(name)
              .append('=')
              .append(URLEncoder.encode(one.toString(), StandardCharsets.UTF_8))
              .append('&');
        }
      }
    });
    return result.toString();
  }

  @PostMapping("/menu/{id}")
  public String updateMenu(
      @PathVariable UUID id,
      @RequestParam String code,
      @RequestParam String name,
      @RequestParam(required = false) String authority,
      @RequestParam(defaultValue = "15") int pageSize,
      @RequestParam(defaultValue = "false") boolean enableExcel,
      @RequestParam(defaultValue = "false") boolean enableDisplay,
      RedirectAttributes redirect) {
    return run(
        redirect,
        "redirect:/admin/menu/" + id,
        () ->
            menuService.updateMenu(
                id, code, name, authority, pageSize, enableExcel, enableDisplay));
  }

  /** 목록 표시 여부: all = 화면의 칸 전체, show = 체크한(목록에 보일) 칸. 체크를 끈 칸 = 목록에서 숨김 */
  @PostMapping("/menu/{id}/list-hidden")
  public String saveListHidden(
      @PathVariable UUID id,
      @RequestParam(name = "all", required = false) List<String> all,
      @RequestParam(name = "show", required = false) List<String> show,
      RedirectAttributes redirect) {
    var shown = show == null ? java.util.Set.<String>of() : java.util.Set.copyOf(show);
    var hidden =
        all == null
            ? List.<String>of()
            : all.stream().filter(label -> !shown.contains(label)).toList();
    return run(
        redirect,
        "redirect:/admin/menu/" + id,
        () -> {
          // 칸 순서(all = 화면에서 끈 순서): 바뀌었으면 조회 쿼리 SELECT 순서를 바꾼다(DMT2 26e7b32 - 칸 순서는 쿼리 순서 그대로). 저장
          // 검사를 거친다
          var read =
              menuService.getMenu(id).getQueries().stream()
                  .filter(q -> q.getKind() == QueryKind.READ)
                  .findFirst()
                  .orElseThrow();
          if (all != null
              && net.luversof.web.dynamiccrud2.adapter.jdbc.SelectColumns.reorderable(
                  read.getQueryText())) {
            var order = new java.util.HashMap<String, Integer>();
            for (int i = 0; i < all.size(); i++) {
              order.putIfAbsent(all.get(i), i);
            }
            var reordered =
                net.luversof.web.dynamiccrud2.adapter.jdbc.SelectColumns.reorder(
                    read.getQueryText(), order);
            if (reordered != null) {
              queryService.save(
                  id,
                  read.getId(),
                  QueryKind.READ,
                  read.getName(),
                  reordered,
                  QueryService.settingsOf(read),
                  read.getAuthority());
            }
          }
          menuService.setListHidden(id, hidden);
        });
  }

  /** 검색 설정: on = 검색칸으로 고른 결과 이름들, op.결과이름 = 방식, kw = 통합 검색에 넣은 결과 이름들 */
  @PostMapping("/menu/{id}/search")
  public String saveSearch(
      @PathVariable UUID id, @RequestParam MultiValueMap<String, String> form) {
    var fields = new LinkedHashMap<String, SearchService.FieldInput>();
    var on = form.get("on") == null ? List.<String>of() : form.get("on");
    for (var label : on) {
      // 모르는 방식 · 고르기면 null - 서비스가 그 컬럼의 기본으로 바꾼다
      var operator = form.getFirst("op." + label);
      var pick = form.getFirst("pick." + label);
      fields.put(
          label,
          new SearchService.FieldInput(
              java.util.Arrays.stream(SearchOperator.values())
                  .filter(o -> o.name().equals(operator))
                  .findFirst()
                  .orElse(null),
              java.util.Arrays.stream(
                      net.luversof.web.dynamiccrud2.domain.SearchSettings.Pick.values())
                  .filter(p -> p.name().equals(pick))
                  .findFirst()
                  .orElse(null),
              form.getFirst("values." + label),
              "true".equals(form.getFirst("req." + label))));
    }
    searchService.saveFields(id, fields, form.get("kw") == null ? List.of() : form.get("kw"));
    return "redirect:/admin/menu/" + id;
  }

  /** 관리 화면 메뉴 줄의 그 자리 수정(이름 · 주소 이름) - 끝나면 그 프로젝트로 돌아온다 */
  @PostMapping("/menu/{id}/rename")
  public String renameMenu(
      @PathVariable UUID id,
      @RequestParam String code,
      @RequestParam String name,
      RedirectAttributes redirect) {
    var projectId = menuService.getMainMenu(menuService.getMenu(id).getMainMenuId()).getProjectId();
    return run(
        redirect, redirectToProject(projectId), () -> menuService.renameMenu(id, code, name));
  }

  /**
   * 메뉴 복사. 메뉴 설정 화면(이름 · 주소 이름을 적어 복사): 성공하면 새 메뉴 설정 화면으로(숨김 상태라 고친 뒤 켠다), 주소 이름이 겹치는 등 실패하면 원래 메뉴로
   * 사유와 함께. 프로젝트 관리 화면의 복사 아이콘(이름 · 주소 이름 없음): 겹치지 않는 이름을 붙여 만들고 프로젝트 관리 화면에 머문다(사용자 결정 11-24)
   */
  @PostMapping("/menu/{id}/copy")
  public String copyMenu(
      @PathVariable UUID id,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String name,
      RedirectAttributes redirect) {
    if (code == null && name == null) {
      var projectId =
          menuService.getMainMenu(menuService.getMenu(id).getMainMenuId()).getProjectId();
      return run(redirect, redirectToProject(projectId), () -> menuService.copyMenu(id));
    }
    try {
      var copy = menuService.copyMenu(id, code, name == null ? "" : name);
      return "redirect:/admin/menu/" + copy.getId();
    } catch (BlueskyException e) {
      redirect.addFlashAttribute("error", messageOf(e));
      return "redirect:/admin/menu/" + id;
    }
  }

  @PostMapping("/menu/{id}/delete")
  public String deleteMenu(@PathVariable UUID id) {
    var projectId = menuService.getMainMenu(menuService.getMenu(id).getMainMenuId()).getProjectId();
    menuService.deleteMenu(id);
    return redirectToProject(projectId);
  }

  // ---- 작업 쿼리 ----

  @GetMapping("/menu/{menuId}/query/new")
  public String newQuery(
      @PathVariable UUID menuId,
      @RequestParam QueryKind kind,
      @RequestHeader(value = HX_REQUEST, required = false) String htmx,
      Model model) {
    var menu = menuService.getMenu(menuId);
    var draft = queryService.draft(menu, kind);
    return editor(
        model, htmx != null, menu, null, kind, null, draft.queryText(), null, null, draft.error());
  }

  @GetMapping("/menu/{menuId}/query/{queryId}")
  public String editQuery(
      @PathVariable UUID menuId,
      @PathVariable UUID queryId,
      @RequestHeader(value = HX_REQUEST, required = false) String htmx,
      Model model) {
    var menu = menuService.getMenu(menuId);
    var query =
        menu.getQueries().stream().filter(q -> q.getId().equals(queryId)).findFirst().orElseThrow();
    return editor(
        model,
        htmx != null,
        menu,
        queryId,
        query.getKind(),
        query.getName(),
        query.getQueryText(),
        query.getAuthority(),
        QueryService.settingsOf(query),
        null);
  }

  /**
   * 기본 쿼리 다시 만들기(htmx 조각 admin/queryTextBox): DB 테이블의 지금 컬럼으로 그 종류의 기본 쿼리를 만들어 입력칸만 바꾼다. 저장은 하지
   * 않는다. 만들 수 없으면(PK · unique 없음 · 연결 실패) 입력칸은 그대로 두고 사유를 보인다
   */
  @PostMapping("/menu/{menuId}/query/draft")
  public String redraftQuery(
      @PathVariable UUID menuId,
      @RequestParam QueryKind kind,
      @RequestParam(defaultValue = "") String queryText,
      Model model) {
    QueryService.Draft draft;
    try {
      draft = queryService.draft(menuService.getMenu(menuId), kind);
    } catch (RuntimeException e) {
      draft = new QueryService.Draft("", Msg.t("admin.query.redraft.failed", e.getMessage()));
    }
    var failed = draft.error() != null || draft.queryText().isBlank();
    model.addAttribute("queryText", failed ? queryText : draft.queryText());
    model.addAttribute("error", draft.error());
    return "admin/queryTextBox";
  }

  /** 쿼리 아래 표(파라미터 · 결과 컬럼 · 경고)를 다시 그린다(htmx) */
  @PostMapping("/menu/{menuId}/query/inspect")
  public String inspect(
      @PathVariable UUID menuId,
      @RequestParam QueryKind kind,
      @RequestParam String queryText,
      @RequestParam MultiValueMap<String, String> form,
      Model model) {
    var menu = menuService.getMenu(menuId);
    model.addAttribute("kind", kind);
    model.addAttribute("menuId", menuId);
    model.addAttribute("inspection", queryService.inspect(menu, kind, queryText, params(form)));
    return "admin/queryInspection";
  }

  /** 감사 로그에 남길 누른 사람 */
  private static String currentUsername() {
    var authentication =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    return authentication == null ? "unknown" : authentication.getName();
  }

  /** 테스트 조회 레이어(htmx 조각): 처음 입력칸엔 메뉴의 조회 쿼리 */
  @GetMapping("/menu/{menuId}/query/test")
  public String testQuery(@PathVariable UUID menuId, Model model) {
    var menu = menuService.getMenu(menuId);
    model.addAttribute("menuId", menuId);
    model.addAttribute(
        "queryText",
        menu.getQueries().stream()
            .filter(q -> q.getKind() == QueryKind.READ)
            .map(MenuQuery::getQueryText)
            .findFirst()
            .orElse(""));
    return "admin/queryTest";
  }

  /** 테스트 조회 실행(htmx 조각 admin/queryTestResult). 파라미터 값은 v.이름, 실행한 쿼리는 감사용으로 로그에 남긴다 */
  @PostMapping("/menu/{menuId}/query/test")
  public String runTestQuery(
      @PathVariable UUID menuId,
      @RequestParam String queryText,
      @RequestParam(defaultValue = "READ") String mode,
      @RequestParam(required = false) String checked,
      @RequestParam MultiValueMap<String, String> form,
      Model model) {
    // 변경(UDP-6642): CHECK = 실행 후 롤백, APPLY = 검사한 같은 쿼리만 반영
    if (!mode.equals("READ")) {
      var apply = mode.equals("APPLY");
      var script = queryService.runScript(menuService.getMenu(menuId), queryText, apply, checked);
      LOG.info(
          "script query menu={} user={} apply={} error={} affected={} query={}",
          menuId,
          currentUsername(),
          apply,
          script.error() != null,
          script.total(),
          queryText.replaceAll("\\s+", " "));
      model.addAttribute("script", script);
      model.addAttribute("netProfile", properties.netName());
      return "admin/queryScriptResult";
    }
    var values = new LinkedHashMap<String, String>();
    form.forEach((key, list) -> {
      if (key.startsWith("v.")) {
        values.put(key.substring(2), list.get(0));
      }
    });
    var run = queryService.testRead(menuService.getMenu(menuId), queryText, values);
    LOG.info(
        "test query menu={} user={} error={} params={} query={}",
        menuId,
        currentUsername(),
        run.error() != null,
        run.params(),
        queryText.replaceAll("\\s+", " "));
    model.addAttribute("run", run);
    return "admin/queryTestResult";
  }

  /** 쿼리 화면 "실행 계획"(htmx 조각, 실행하지 않음) */
  @PostMapping("/menu/{menuId}/query/explain")
  public String explain(
      @PathVariable UUID menuId,
      @RequestParam QueryKind kind,
      @RequestParam String queryText,
      Model model) {
    model.addAttribute(
        "explain", queryService.explain(menuService.getMenu(menuId), kind, queryText));
    return "admin/queryExplain";
  }

  @PostMapping("/menu/{menuId}/query")
  public String saveQuery(
      @PathVariable UUID menuId,
      @RequestParam(required = false) UUID queryId,
      @RequestParam QueryKind kind,
      @RequestParam(required = false) String name,
      @RequestParam String queryText,
      @RequestParam(required = false) String authority,
      @RequestParam MultiValueMap<String, String> form,
      @RequestHeader(value = HX_REQUEST, required = false) String htmx,
      Model model) {
    var settings = params(form);
    var layer = htmx != null;
    try {
      queryService.save(menuId, queryId, kind, name, queryText, settings, authority);
    } catch (BlueskyException e) {
      var menu = menuService.getMenu(menuId);
      return editor(
          model, layer, menu, queryId, kind, name, queryText, authority, settings, messageOf(e));
    }
    if (!layer) {
      return "redirect:/admin/menu/" + menuId;
    }
    // 레이어에서 저장: 메뉴 관리 화면을 새로 고쳐 쿼리 목록 · 검색 설정을 다시 그린다(스크롤 위치는 지킨다)
    ((org.springframework.web.context.request.ServletRequestAttributes)
            org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
        .getResponse()
        .setHeader("HX-Refresh", "true");
    return "menu/empty";
  }

  @PostMapping("/menu/{menuId}/query/{queryId}/delete")
  public String deleteQuery(
      @PathVariable UUID menuId, @PathVariable UUID queryId, RedirectAttributes redirect) {
    return run(
        redirect, "redirect:/admin/menu/" + menuId, () -> queryService.delete(menuId, queryId));
  }

  // ---- 필드 ----

  @GetMapping("/table/{id}")
  public String table(
      @PathVariable UUID id, @RequestParam(required = false) UUID menu, Model model) {
    var dbTable = fieldService.get(id);
    model.addAttribute("dbTable", dbTable);
    addSource(model, dbTable);
    model.addAttribute("menuId", menu);
    // 메뉴에서 왔으면 그 메뉴 아래로, 아니면 프로젝트 관리 바로 아래로(테이블은 여러 메뉴가 공유한다)
    var crumbs = new java.util.ArrayList<Crumb>();
    if (menu != null) {
      var owner = menuService.getMenu(menu);
      crumbs.addAll(pathTo(owner, true));
    } else {
      crumbs.add(new Crumb(Msg.t("admin.index.title"), "/admin"));
    }
    crumbs.add(new Crumb(Msg.t("admin.table.name", model.getAttribute("targetNoun")), null));
    model.addAttribute("breadcrumb", crumbs);
    model.addAttribute(
        "fields",
        dbTable.getFields().stream()
            .sorted(
                java.util.Comparator.comparing(
                        net.luversof.web.dynamiccrud2.domain.DbField::isVirtual)
                    .thenComparing(net.luversof.web.dynamiccrud2.domain.DbField::getDisplayOrder))
            .toList());
    model.addAttribute("inputTypes", InputType.values());
    // 화면 안내: 필드 설정은 메뉴가 아니라 테이블 단위 - 함께 쓰는 메뉴를 보인다(사용자 요청 12-02)
    model.addAttribute(
        "sharedMenus",
        menuService.menusOfTable(id).stream()
            .map(m ->
                new Crumb(
                    menuService.getMainMenu(m.getMainMenuId()).getName() + " › " + m.getName(),
                    "/admin/menu/" + m.getId()))
            .sorted(java.util.Comparator.comparing(Crumb::label))
            .toList());
    // 인덱스 표와 정렬 안내: 정렬은 어떤 인덱스의 첫 컬럼일 때 인덱스를 쓴다(못 읽으면 표에 사유, 안내는 생략)
    var title =
        (dbTable.getSchemaName() == null ? "" : dbTable.getSchemaName() + ".")
            + dbTable.getTableName();
    SearchService.TableIndexes indexes;
    java.util.Set<String> leading;
    try {
      var meta = fieldService.readMeta(dbTable);
      indexes = new SearchService.TableIndexes(title, meta.indexes(), null, meta);
      leading = meta.indexLeadingColumns();
    } catch (RuntimeException e) {
      indexes = new SearchService.TableIndexes(title, List.of(), Msg.t("index.readFailed"), null);
      leading = null;
    }
    model.addAttribute("indexes", indexes);
    model.addAttribute("indexLeading", leading);
    return "admin/table";
  }

  /**
   * 필드 화면 "저장"(전체 한 번, 사용자 결정 12-02): 줄마다 f.{번호}.columnName · f.{번호}.label … 로 온다. 화면 스크립트(js/ui.js
   * [data-dirty-form])는 바뀐 줄만 보내고, 스크립트 없이 모두 와도 이력은 바뀐 필드만 남는다. 체크칸은 꺼지면 오지 않는다 - 그 줄이 왔으면 false
   */
  @PostMapping("/table/{id}/fields")
  public String updateFields(
      @PathVariable UUID id,
      @RequestParam Map<String, String> params,
      @RequestParam(required = false) UUID menu,
      RedirectAttributes redirect) {
    try {
      var edits = new java.util.ArrayList<FieldService.FieldEdit>();
      for (var key : params.keySet()) {
        if (!key.startsWith("f.") || !key.endsWith(".columnName")) {
          continue;
        }
        var row = key.substring(0, key.length() - "columnName".length());
        var maxLength = params.get(row + "maxLength");
        edits.add(
            new FieldService.FieldEdit(
                params.get(key),
                params.get(row + "label"),
                InputType.valueOf(params.get(row + "inputType")),
                maxLength == null || maxLength.isBlank()
                    ? null
                    : Integer.valueOf(maxLength.strip()),
                "true".equals(params.get(row + "sortable")),
                "true".equals(params.get(row + "updatable")),
                params.get(row + "valueOptions"),
                params.get(row + "dateFormat"),
                params.get(row + "placeholder"),
                params.get(row + "help")));
      }
      fieldService.updateFields(id, edits);
      redirect.addFlashAttribute("notice", Msg.t("admin.table.saved", edits.size()));
    } catch (IllegalArgumentException e) {
      redirect.addFlashAttribute("error", e.getMessage());
    }
    return redirectToTable(id, menu);
  }

  @PostMapping("/table/{id}/resync")
  public String resync(@PathVariable UUID id, @RequestParam(required = false) UUID menu) {
    fieldService.resync(id);
    return redirectToTable(id, menu);
  }

  /** 필드 화면은 여러 메뉴가 공유한다 - 들어온 메뉴(menu)를 들고 다녀 "← 메뉴" 로 돌아가게 한다 */
  private static String redirectToTable(UUID id, UUID menu) {
    return "redirect:/admin/table/" + id + (menu == null ? "" : "?menu=" + menu);
  }

  // ---- 공통 ----

  /** layer = 메뉴 관리 화면의 레이어로 뜨는 조각(htmx 요청), 아니면 단독 화면 */
  private String editor(
      Model model,
      boolean layer,
      Menu menu,
      UUID queryId,
      QueryKind kind,
      String name,
      String queryText,
      String authority,
      Map<String, ParamSetting> settings,
      String error) {
    model.addAttribute("menu", menu);
    model.addAttribute("queryId", queryId);
    model.addAttribute("kind", kind);
    var crumbs = pathTo(menu, true);
    crumbs.add(
        new Crumb(
            Msg.t(
                queryId == null ? "admin.query.title.add" : "admin.query.title.edit", kind.name()),
            null));
    model.addAttribute("breadcrumb", crumbs);
    model.addAttribute("name", name == null ? "" : name);
    model.addAttribute("queryText", queryText == null ? "" : queryText);
    model.addAttribute("authority", authority == null ? "" : authority);
    model.addAttribute("error", error);
    model.addAttribute(
        "inspection",
        queryText == null || queryText.isBlank()
            ? QueryService.QueryInspection.EMPTY
            : queryService.inspect(menu, kind, queryText, settings));
    model.addAttribute("layer", layer);
    // 쿼리를 쓸 때 보도록 조회 쿼리가 쓰는 테이블들의 인덱스(예전엔 메뉴 관리 화면에 있었다 - 사용자 결정 2026-11-23)
    model.addAttribute("indexTables", searchService.setup(menu).tables());
    return layer ? "admin/queryEditor" : "admin/query";
  }

  /** 폼의 p.{이름}.role · p.{이름}.required · p.{이름}.defaultValue 를 모은다. required 가 없으면 선택. */
  static Map<String, ParamSetting> params(MultiValueMap<String, String> form) {
    var result = new LinkedHashMap<String, ParamSetting>();
    form.forEach((key, values) -> {
      if (key.startsWith("p.") && key.endsWith(".role")) {
        var name = key.substring(2, key.length() - ".role".length());
        result.put(
            name,
            new ParamSetting(
                Role.valueOf(values.get(0)),
                form.containsKey("p." + name + ".required"),
                emptyToNull(form.getFirst("p." + name + ".defaultValue"))));
      }
    });
    return result;
  }

  private static String redirectToProject(UUID projectId) {
    return REDIRECT_INDEX + "?project=" + projectId;
  }

  private static String run(RedirectAttributes redirect, String view, Runnable action) {
    try {
      action.run();
    } catch (BlueskyException e) {
      redirect.addFlashAttribute("error", messageOf(e));
    }
    return view;
  }

  private static String messageOf(BlueskyException e) {
    var message = QueryErrorCode.messageOf(e);
    return message == null ? e.getErrorCode() : message;
  }

  private static String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}

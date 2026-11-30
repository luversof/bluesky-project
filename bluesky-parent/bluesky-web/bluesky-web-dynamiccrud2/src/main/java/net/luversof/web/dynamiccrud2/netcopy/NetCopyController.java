package net.luversof.web.dynamiccrud2.netcopy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import net.luversof.web.dynamiccrud2.admin.controller.AdminController;
import net.luversof.web.dynamiccrud2.admin.service.MenuService;
import net.luversof.web.dynamiccrud2.admin.service.SettingLogService;
import net.luversof.web.dynamiccrud2.config.Dynamiccrud2Properties;
import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Action;
import net.luversof.web.dynamiccrud2.domain.SettingLog.Target;
import tools.jackson.databind.json.JsonMapper;

/**
 * 보내는 망 관리 화면: 프로젝트 관리 화면의 "○○망으로 내보내기" 레이어(UDP-6625). 이 서버는 권한(고른 메뉴마다 그 프로젝트의 관리 권한 ROLE_ADMIN)을
 * 확인하고 표에 서명만 하며, 받는 망 호출은 브라우저가 한다(사용자 결정 11-30 - 망끼리 서버는 서로 닿지 않는다, js/netcopy.js). 받는 망이 돌려준 결과는
 * 이 서버가 화면으로 그린다(render).
 */
@Controller
@RequestMapping("/admin/netcopy")
public class NetCopyController {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final MenuService menuService;
  private final NetCopySender sender;
  private final NetCopyKeys keys;
  private final SettingLogService settingLog;
  private final Dynamiccrud2Properties properties;
  private final net.luversof.web.dynamiccrud2.admin.service.FieldService fieldService;
  private final net.luversof.web.dynamiccrud2.repository.DbTableRepository dbTableRepository;

  public NetCopyController(
      MenuService menuService,
      NetCopySender sender,
      NetCopyKeys keys,
      SettingLogService settingLog,
      Dynamiccrud2Properties properties,
      net.luversof.web.dynamiccrud2.admin.service.FieldService fieldService,
      net.luversof.web.dynamiccrud2.repository.DbTableRepository dbTableRepository) {
    this.fieldService = fieldService;
    this.dbTableRepository = dbTableRepository;
    this.menuService = menuService;
    this.sender = sender;
    this.keys = keys;
    this.settingLog = settingLog;
    this.properties = properties;
  }

  /**
   * 내보내기 단추에 쓸 대상 망(설정에 없으면 단추가 없다). 사용 화면 단추의 권한(netcopyAdmin)은 MenuPageController 가 그 프로젝트로 정한다
   */
  @ControllerAdvice(
      assignableTypes = {
        AdminController.class,
        net.luversof.web.dynamiccrud2.menu.controller.MenuPageController.class
      })
  static class TargetsAdvice {
    private final Dynamiccrud2Properties properties;

    TargetsAdvice(Dynamiccrud2Properties properties) {
      this.properties = properties;
    }

    @ModelAttribute("netcopyTargets")
    List<String> netcopyTargets() {
      return properties.netcopyTargets().keySet().stream().sorted().toList();
    }
  }

  @GetMapping
  public String form(@RequestParam UUID project, @RequestParam String target, Model model) {
    model.addAttribute(
        "node",
        menuService.tree().stream()
            .filter(n -> n.project().getId().equals(project))
            .findFirst()
            .orElseThrow());
    model.addAttribute("target", checkedTarget(target));
    model.addAttribute("source", properties.netName());
    model.addAttribute("publicKey", keys.publicKey());
    return "admin/netcopyForm";
  }

  /** 권한을 확인하고 서명한 표 · 내용을 화면에 넘긴다 - 화면 스크립트가 받는 망에 보낸다 */
  @PostMapping("/prepare")
  public String prepare(
      @RequestParam String target,
      @RequestParam(name = "menu", required = false) List<UUID> menuIds,
      @RequestParam(defaultValue = "false") boolean apply,
      Model model) {
    model.addAttribute("target", checkedTarget(target));
    model.addAttribute("apply", apply);
    if (menuIds == null || menuIds.isEmpty()) {
      model.addAttribute("error", Msg.t("netcopy.noneSelected"));
      return "admin/netcopyResult";
    }
    var menus = String.join(",", menuIds.stream().map(UUID::toString).toList());
    model.addAttribute(
        "payload",
        payload(
            sender.prepare(target, currentUser(), menuIds),
            "settings",
            apply,
            "/admin/netcopy/render",
            Map.of("target", target, "apply", String.valueOf(apply), "menus", menus)));
    return "admin/netcopySend";
  }

  // ---- 데이터 복사(UDP-6626): 사용 화면 목록에서 고른 행 ----

  /** 고른 행(서명된 목록 행)을 기준 테이블에서 다시 읽어 서명한 표와 함께 넘긴다. rowsJson = 다시 보낼 때(복사) 쓰는 같은 행들 */
  @PostMapping("/data/prepare")
  public String prepareData(
      @RequestParam String target,
      @RequestParam UUID menu,
      @RequestParam(name = "rows", required = false) List<String> rows,
      @RequestParam(required = false) String rowsJson,
      @RequestParam(defaultValue = "false") boolean apply,
      @RequestParam(defaultValue = DataBundle.UPSERT) String mode,
      Model model) {
    model.addAttribute("target", checkedTarget(target));
    model.addAttribute("apply", apply);
    model.addAttribute("mode", mode);
    var picked =
        rowsJson != null && !rowsJson.isBlank()
            ? JSON.readValue(rowsJson, new tools.jackson.core.type.TypeReference<List<String>>() {})
            : rows;
    if (picked == null || picked.isEmpty()) {
      model.addAttribute("error", Msg.t("netcopy.data.noneSelected"));
      return "admin/netcopyDataResult";
    }
    try {
      model.addAttribute(
          "payload",
          payload(
              sender.prepareData(target, currentUser(), menu, picked, mode),
              "data",
              apply,
              "/admin/netcopy/data/render",
              Map.of(
                  "target",
                  target,
                  "apply",
                  String.valueOf(apply),
                  "menu",
                  menu.toString(),
                  "rowsJson",
                  JSON.writeValueAsString(picked),
                  "mode",
                  mode)));
      model.addAttribute("title", Msg.t("netcopy.data.title", target));
    } catch (IllegalArgumentException e) {
      model.addAttribute("error", e.getMessage());
      return "admin/netcopyDataResult";
    }
    return "admin/netcopySend";
  }

  /** 받는 망 데이터 결과를 그린다. 복사 단추는 새로 생김 · 바뀜 행만 다시 보낸다(같음 · 불가는 뺀다). 저장했으면 이 망 설정 이력에 한 줄 */
  @PostMapping("/data/render")
  public String renderData(
      @RequestParam String target,
      @RequestParam boolean apply,
      @RequestParam UUID menu,
      @RequestParam String rowsJson,
      @RequestParam(defaultValue = DataBundle.UPSERT) String mode,
      @RequestParam(required = false) String result,
      @RequestParam(required = false) String error,
      Model model) {
    model.addAttribute("target", checkedTarget(target));
    model.addAttribute("apply", apply);
    model.addAttribute("menu", menu.toString());
    model.addAttribute("mode", mode);
    // 방식을 바꿔 다시 검사할 때 쓰는 처음 고른 행 전부
    model.addAttribute("rowsJson", rowsJson);
    if (error != null && !error.isBlank()) {
      model.addAttribute("error", Msg.t("netcopy.error.rejected", target, error));
      return "admin/netcopyDataResult";
    }
    var parsed = JSON.readValue(result, NetCopySettingsService.Result.class);
    model.addAttribute("result", parsed);
    List<String> rows =
        JSON.readValue(rowsJson, new tools.jackson.core.type.TypeReference<List<String>>() {});
    var pass = new java.util.ArrayList<String>();
    for (int i = 0; i < parsed.items().size() && i < rows.size(); i++) {
      var status = parsed.items().get(i).status();
      if (status == NetCopySettingsService.Status.NEW
          || status == NetCopySettingsService.Status.CHANGED) {
        pass.add(rows.get(i));
      }
    }
    model.addAttribute("passCount", pass.size());
    model.addAttribute("passJson", JSON.writeValueAsString(pass));
    if (apply) {
      var saved =
          parsed.items().stream()
              .filter(i ->
                  i.status() == NetCopySettingsService.Status.NEW
                      || i.status() == NetCopySettingsService.Status.CHANGED)
              .count();
      var m = menuService.getMenu(menu);
      settingLog.record(
          Target.MENU,
          Action.NETCOPY,
          menu,
          m.getName(),
          null,
          menu,
          null,
          Map.of("netcopy", Msg.t("netcopy.data.sentLog", target, saved, parsed.failures())));
    }
    return "admin/netcopyDataResult";
  }

  /** 받는 망이 돌려준 결과(또는 오류)를 그린다. 저장이 됐으면 이 망 설정 이력에 "망복사 보냄" */
  @PostMapping("/render")
  public String render(
      @RequestParam String target,
      @RequestParam boolean apply,
      @RequestParam String menus,
      @RequestParam(required = false) String result,
      @RequestParam(required = false) String error,
      Model model) {
    model.addAttribute("target", checkedTarget(target));
    model.addAttribute("apply", apply);
    var menuIds =
        Arrays.stream(menus.split(",")).filter(s -> !s.isBlank()).map(UUID::fromString).toList();
    if (error != null && !error.isBlank()) {
      model.addAttribute("error", Msg.t("netcopy.error.rejected", target, error));
      return "admin/netcopyResult";
    }
    var parsed = JSON.readValue(result, NetCopySettingsService.Result.class);
    model.addAttribute("result", parsed);
    var paths = sender.paths(menuIds);
    var failed =
        parsed.items().stream()
            .filter(i -> i.status() == NetCopySettingsService.Status.FAIL)
            .map(NetCopySettingsService.ItemResult::path)
            .toList();
    // 저장할 때는 받는 망에서 불가인 메뉴를 빼고 보낸다(사용자 결정 11-30)
    model.addAttribute(
        "passIds",
        paths.entrySet().stream()
            .filter(e -> !failed.contains(e.getKey()))
            .map(e -> e.getValue().toString())
            .toList());
    if (apply && parsed.applied()) {
      var projectId =
          menuService
              .getMainMenu(menuService.getMenu(menuIds.getFirst()).getMainMenuId())
              .getProjectId();
      settingLog.record(
          Target.PROJECT,
          Action.NETCOPY,
          projectId,
          target,
          projectId,
          null,
          null,
          Map.of("netcopy", target + ": " + String.join(", ", paths.keySet())));
    }
    return "admin/netcopyResult";
  }

  /** 테이블 화면: 망복사 데이터 짝 맞출 칸(쉼표로). 그 테이블에 있는 컬럼만, 비우면 지운다 */
  @PostMapping("/table/{id}/copy-keys")
  public String copyKeys(
      @org.springframework.web.bind.annotation.PathVariable UUID id,
      @RequestParam(defaultValue = "") String copyKeys,
      @RequestParam(required = false) UUID menu) {
    var table = fieldService.get(id);
    var names =
        table.getFields().stream()
            .map(net.luversof.web.dynamiccrud2.domain.DbField::getColumnName)
            .toList();
    var picked =
        Arrays.stream(copyKeys.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    var unknown = picked.stream().filter(c -> !names.contains(c)).toList();
    if (!unknown.isEmpty()) {
      throw new IllegalArgumentException(
          Msg.t("admin.table.copyKeys.unknown", String.join(", ", unknown)));
    }
    var before = String.join(", ", table.getCopyKeys());
    table.setCopyKeys(picked);
    dbTableRepository.save(table);
    settingLog.record(
        Target.FIELD,
        Action.UPDATE,
        id,
        table.getTableName(),
        null,
        null,
        Map.of("copyKeys", before),
        Map.of("copyKeys", String.join(", ", picked)));
    return "redirect:/admin/table/" + id + (menu == null ? "" : "?menu=" + menu);
  }

  /**
   * 화면 스크립트(js/netcopy.js)에 넘길 것: 받는 망 주소 · 종류 · 표 · 내용 · 결과를 그릴 주소와 값. script 안에 넣으므로 &lt; 를
   * 이스케이프해 쿼리 · 데이터 글자 속 &lt;/script&gt; 가 태그를 닫지 못하게(파싱한 값은 같아 해시가 맞는다)
   */
  private String payload(
      NetCopySender.Prepared prepared,
      String kind,
      boolean apply,
      String renderUrl,
      Map<String, String> renderValues) {
    var payload = new java.util.LinkedHashMap<String, Object>();
    payload.put("url", prepared.url());
    payload.put("kind", kind);
    payload.put("apply", apply);
    payload.put("source", properties.netName());
    payload.put("ticket", prepared.ticket());
    payload.put("bundle", prepared.bundle());
    payload.put("render", Map.of("url", renderUrl, "values", renderValues));
    return JSON.writeValueAsString(payload).replace("<", "\\u003c");
  }

  /** 표에 적을 누른 사람(관리 화면은 AdminAccessInterceptor 가 ROLE_ADMIN 만 들인다) */
  private static String currentUser() {
    var authentication =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    return authentication == null ? "unknown" : authentication.getName();
  }

  private String checkedTarget(String target) {
    if (!properties.netcopyTargets().containsKey(target)) {
      throw new IllegalArgumentException(Msg.t("netcopy.error.unknownTarget", target));
    }
    return target;
  }
}

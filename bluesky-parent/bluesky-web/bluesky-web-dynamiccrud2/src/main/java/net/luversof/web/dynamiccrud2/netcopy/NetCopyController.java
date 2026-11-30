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

  public NetCopyController(
      MenuService menuService,
      NetCopySender sender,
      NetCopyKeys keys,
      SettingLogService settingLog,
      Dynamiccrud2Properties properties) {
    this.menuService = menuService;
    this.sender = sender;
    this.keys = keys;
    this.settingLog = settingLog;
    this.properties = properties;
  }

  /** 프로젝트 관리 화면의 내보내기 단추에 쓸 대상 망(설정에 없으면 단추가 없다) */
  @ControllerAdvice(assignableTypes = AdminController.class)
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
    model.addAttribute("prepared", sender.prepare(target, currentUser(), menuIds));
    model.addAttribute("source", properties.netName());
    model.addAttribute("menus", String.join(",", menuIds.stream().map(UUID::toString).toList()));
    return "admin/netcopySend";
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

  /** script 안에 넣을 JSON: &lt; 를 이스케이프해 쿼리 글자 속 &lt;/script&gt; 가 태그를 닫지 못하게(파싱한 값은 같아 해시가 맞는다) */
  public static String scriptJson(NetCopySender.Prepared prepared) {
    return JSON.writeValueAsString(Map.of("ticket", prepared.ticket(), "bundle", prepared.bundle()))
        .replace("<", "\\u003c");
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

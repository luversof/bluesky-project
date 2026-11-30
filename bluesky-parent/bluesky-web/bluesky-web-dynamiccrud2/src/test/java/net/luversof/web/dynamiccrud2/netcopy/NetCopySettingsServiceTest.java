package net.luversof.web.dynamiccrud2.netcopy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import net.luversof.GeneralWebTest;
import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver;
import net.luversof.web.dynamiccrud2.admin.service.MenuService;
import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Status;
import net.luversof.web.dynamiccrud2.repository.MenuRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * 망복사 설정 검사 · 저장(받는 망 쪽)을 같은 망에서: 자기 메뉴를 보내면 모두 같음, 주소 이름만 바꾸면 새 메뉴. 검사는 되돌리고 저장만 남는다. 만든 프로젝트는 끝에
 * 지운다.
 */
class NetCopySettingsServiceTest implements GeneralWebTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired NetCopySender sender;
  @Autowired NetCopySettingsService settings;
  @Autowired MenuService menuService;
  @Autowired MenuRepository menuRepository;
  @Autowired DatabaseAdapterResolver resolver;

  @Test
  void checkRollsBackAndApplyCreates() {
    var ref =
        resolver.resolve("dynamiccrud2").listTables().stream()
            .filter(t -> t.name().equals("Project"))
            .findFirst()
            .orElseThrow();
    var project =
        menuService.saveProject(
            null, "nc" + UUID.randomUUID().toString().substring(0, 8), "netcopy-test");
    try {
      var mainMenu = menuService.saveMainMenu(null, project.getId(), "main", "main");
      var menu = menuService.createMenu(mainMenu.getId(), "list", "list", "dynamiccrud2", ref);
      menuService.setListHidden(menu.getId(), List.of("name"));

      // 선을 타는 모양(JSON)으로 한 번 돌려 받는다
      var bundle =
          JSON.readValue(
              JSON.writeValueAsString(sender.bundle(List.of(menu.getId()))), SettingsBundle.class);
      var same = settings.run(bundle, "tester (rc)", false);
      assertThat(same.applied()).isFalse();
      assertThat(same.items())
          .as(same.items().toString())
          .extracting(NetCopySettingsService.ItemResult::status)
          .containsOnly(Status.SAME);

      // 주소 이름을 바꾸면 새 메뉴 - 검사는 저장하지 않는다
      var item = bundle.projects().getFirst().mainMenus().getFirst().menus().getFirst();
      var renamed =
          new SettingsBundle.MenuItem(
              "list2",
              item.name(),
              item.authority(),
              item.displayOrder(),
              item.enableDisplay(),
              item.options(),
              item.table(),
              item.queries());
      var mainItem = bundle.projects().getFirst().mainMenus().getFirst();
      var projectItem = bundle.projects().getFirst();
      var changed =
          new SettingsBundle(
              List.of(
                  new SettingsBundle.ProjectItem(
                      projectItem.code(),
                      projectItem.name(),
                      projectItem.displayOrder(),
                      projectItem.enableDisplay(),
                      List.of(
                          new SettingsBundle.MainMenuItem(
                              mainItem.code(),
                              mainItem.name(),
                              mainItem.displayOrder(),
                              mainItem.enableDisplay(),
                              List.of(renamed))))),
              bundle.tables());
      var check = settings.run(changed, "tester (rc)", false);
      assertThat(check.items()).anyMatch(i -> i.kind().equals("MENU") && i.status() == Status.NEW);
      assertThat(menuRepository.findByMainMenuIdAndCode(mainMenu.getId(), "list2")).isEmpty();

      var applied = settings.run(changed, "tester (rc)", true);
      assertThat(applied.applied()).isTrue();
      var copy = menuRepository.findByMainMenuIdAndCode(mainMenu.getId(), "list2").orElseThrow();
      assertThat(copy.getListHidden()).isEqualTo("name");
      assertThat(copy.getQueries()).hasSameSizeAs(menu.getQueries());
    } finally {
      menuService.tree().stream()
          .filter(n -> n.project().getId().equals(project.getId()))
          .forEach(n ->
              n.mainMenus()
                  .forEach(mm -> {
                    mm.menus().forEach(m -> menuService.deleteMenu(m.getId()));
                    menuService.deleteMainMenu(mm.mainMenu().getId());
                  }));
      menuService.deleteProject(project.getId());
    }
  }
}

package net.luversof.web.dynamiccrud2.netcopy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import net.luversof.GeneralWebTest;
import net.luversof.web.dynamiccrud2.adapter.ColumnMeta;
import net.luversof.web.dynamiccrud2.adapter.DatabaseAdapterResolver;
import net.luversof.web.dynamiccrud2.admin.service.MenuService;
import net.luversof.web.dynamiccrud2.menu.service.ValueConverter;
import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.ItemResult;
import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Status;
import net.luversof.web.dynamiccrud2.repository.ProjectRepository;

/**
 * 망복사 데이터(받는 망 쪽)를 같은 망에서: 설정 DB Project 테이블을 기준 테이블로 둔 메뉴에 그 행을 보내면 같음, 이름만 바꾸면 바뀜(이름), 없는 id 는 새로
 * 생김. 검사는 쓰지 않고 저장만 쓴다. 만든 프로젝트는 끝에 지운다.
 */
class NetCopyDataServiceTest implements GeneralWebTest {

  @Autowired NetCopyDataService data;
  @Autowired MenuService menuService;
  @Autowired ProjectRepository projectRepository;
  @Autowired DatabaseAdapterResolver resolver;

  @Test
  void matchesByKeyAndWritesOnlyOnApply() {
    var adapter = resolver.resolve("dynamiccrud2");
    var ref =
        adapter.listTables().stream()
            .filter(t -> t.name().equals("Project"))
            .findFirst()
            .orElseThrow();
    var meta = adapter.readTable(ref);
    var columns = meta.columns().stream().map(ColumnMeta::name).toList();
    var owner =
        menuService.saveProject(
            null, "nd" + UUID.randomUUID().toString().substring(0, 8), "netcopy-data-test");
    UUID copyId = null;
    try {
      var mainMenu = menuService.saveMainMenu(null, owner.getId(), "main", "main");
      menuService.createMenu(mainMenu.getId(), "list", "list", "dynamiccrud2", ref);
      var row = new LinkedHashMap<String, Object>();
      var current = adapter.currentRow(ref, columns, Map.of("id", owner.getId()));
      for (int i = 0; i < columns.size(); i++) {
        row.put(
            columns.get(i), current.get(i) == null ? null : ValueConverter.toText(current.get(i)));
      }
      var table =
          new SettingsBundle.TableRefItem("dynamiccrud2", ref.catalog(), ref.schema(), ref.name());
      var renamed = new LinkedHashMap<>(row);
      renamed.put("name", "netcopy-data-renamed");
      copyId = UUID.randomUUID();
      var added = new LinkedHashMap<>(row);
      added.put("id", copyId.toString());
      added.put("code", "nc" + copyId.toString().substring(0, 8));
      // 키가 비면 col = NULL 이 늘 0건이라 새 행으로 보고 복사할 때마다 쌓였다 - 그 행만 실패
      var noKey = new LinkedHashMap<>(added);
      noKey.put("id", null);
      var bundle =
          new DataBundle(
              owner.getCode(),
              "main",
              "list",
              table,
              columns,
              List.of(row, renamed, added, noKey),
              DataBundle.UPSERT);

      var check = data.run(bundle, "tester (rc)", false);
      assertThat(check.items())
          .as(check.items().toString())
          .extracting(ItemResult::status)
          .containsExactly(Status.SAME, Status.CHANGED, Status.NEW, Status.FAIL);
      assertThat(check.items().get(1).changes()).containsExactly("name");
      assertThat(check.items().get(3).reason()).contains("id");
      assertThat(projectRepository.findById(copyId)).isEmpty();
      assertThat(projectRepository.findById(owner.getId()).orElseThrow().getName())
          .isEqualTo("netcopy-data-test");

      var applied =
          data.run(
              new DataBundle(
                  owner.getCode(),
                  "main",
                  "list",
                  table,
                  columns,
                  List.of(renamed, added),
                  DataBundle.UPSERT),
              "tester (rc)",
              true);
      assertThat(applied.failures()).as(applied.items().toString()).isZero();
      assertThat(projectRepository.findById(owner.getId()).orElseThrow().getName())
          .isEqualTo("netcopy-data-renamed");
      assertThat(projectRepository.findById(copyId)).isPresent();

      // 늘 새로 넣기: 같은 행이 있어도 짝을 맞추지 않고 모두 새로 생김(검사만 - 이 테이블은 id 가 자동 증가가 아니라 넣으면 키가 겹친다)
      var insertOnly =
          data.run(
              new DataBundle(
                  owner.getCode(), "main", "list", table, columns, List.of(row), DataBundle.INSERT),
              "tester (rc)",
              false);
      assertThat(insertOnly.items()).extracting(ItemResult::status).containsExactly(Status.NEW);
    } finally {
      if (copyId != null && projectRepository.existsById(copyId)) {
        projectRepository.deleteById(copyId);
      }
      menuService.tree().stream()
          .filter(n -> n.project().getId().equals(owner.getId()))
          .forEach(n ->
              n.mainMenus()
                  .forEach(mm -> {
                    mm.menus().forEach(m -> menuService.deleteMenu(m.getId()));
                    menuService.deleteMainMenu(mm.mainMenu().getId());
                  }));
      menuService.deleteProject(owner.getId());
    }
  }
}

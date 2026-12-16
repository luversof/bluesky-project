package net.luversof.web.dynamiccrud2.menu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.repository.MenuRepository;

class MenuReadTimeoutsTest {

  /** 조회는 됐는데 기록을 못 남겼다고 목록 화면까지 실패하면 안 된다 */
  @Test
  void failedRecordDoesNotBreakTheRead() {
    var repository = mock(MenuRepository.class);
    when(repository.updateOptions(any(), any())).thenThrow(new QueryTimeoutException("lock"));
    var timeouts = new MenuReadTimeouts(repository);
    var menu = new Menu();

    assertThatCode(
            () -> {
              timeouts.record(menu);
              timeouts.slowRead(menu, new MenuReadTimeouts.Slow("admin.menu.slowRead", "7.0"));
            })
        .doesNotThrowAnyException();
    assertThat(timeouts.slowRead(menu)).isNull();
  }

  /** 망 복사로 받은 설정으로 바꿔도 이 DB 에서 잰 느린 조회 기록은 남는다 */
  @Test
  void replacingSettingsKeepsOwnRecords() {
    var menu = new Menu();
    menu.setOptions(Map.of("listHidden", "old"));
    menu.setSlowRead(Map.of("key", "admin.menu.slowRead"));

    menu.replaceSettingOptions(Map.of("listHidden", "new"));
    assertThat(menu.getListHidden()).isEqualTo("new");
    assertThat(menu.getSlowRead()).containsEntry("key", "admin.menu.slowRead");

    menu.replaceSettingOptions(null);
    assertThat(menu.settingOptions()).isNullOrEmpty();
    assertThat(menu.getSlowRead()).isNotNull();
  }
}

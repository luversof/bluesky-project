package net.luversof.app.google.service.sheets;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import net.luversof.app.google.constant.GoogleSpreadSheetInfoType;
import net.luversof.app.google.domain.GoogleIamServiceAccountInfo;
import net.luversof.app.google.service.GoogleIamServiceAccountInfoService;
import net.luversof.app.google.service.GoogleSpreadSheetInfoService;

/** 시트를 못 읽으면 빈 목록이 아니라 예외 - 빈 목록이면 종목 가져오기가 태그를 모두 지우고 성공이라 적었다(2026-12-01 감사). */
class GoogleSheetServiceReadFailureTest {

  @Test
  void unreadableServiceAccountKeyThrows() {
    var userId = UUID.randomUUID();
    var account = new GoogleIamServiceAccountInfo();
    account.setId(UUID.randomUUID());
    account.setKeyStr("not a service account json");
    var accountService = mock(GoogleIamServiceAccountInfoService.class);
    when(accountService.findByUserId(userId)).thenReturn(account);

    var service = new GoogleSheetService();
    ReflectionTestUtils.setField(service, "googleIamServiceAccountInfoService", accountService);
    ReflectionTestUtils.setField(
        service, "googleSpreadSheetInfoService", mock(GoogleSpreadSheetInfoService.class));

    assertThatThrownBy(() ->
            service.getSpreadSheetValueList(userId, GoogleSpreadSheetInfoType.STOCK_STOCKITEM))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("STOCK_STOCKITEM");
  }
}

package net.luversof.app.google.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

import net.luversof.GeneralTest;
import net.luversof.app.google.constant.GoogleSheetsApiCase;
import net.luversof.app.google.domain.GoogleIamServiceAccountInfo;
import net.luversof.app.google.domain.GoogleSpreadSheetInfo;

/** 시트 종류마다 저장. 실제 사용자 행은 건드리지 않고, 새 서비스 계정 정보에 붙여 넣고 지운다. */
public class GoogleSpreadSheetInfoRepositoryTest implements GeneralTest {

  @Autowired private GoogleSpreadSheetInfoRepository googleSpreadSheetInfoRepository;

  @Autowired private GoogleIamServiceAccountInfoRepository googleIamServiceAccountInfoRepository;

  @ParameterizedTest
  @EnumSource(GoogleSheetsApiCase.class)
  void 시트_종류마다_저장한다(GoogleSheetsApiCase googleSheetsApiCase) {
    var account = new GoogleIamServiceAccountInfo();
    account.setUserId(UUID.randomUUID());
    account.setKeyStr("testKeyStr");
    account = googleIamServiceAccountInfoRepository.save(account);

    GoogleSpreadSheetInfo info = new GoogleSpreadSheetInfo();
    info.setGoogleIamServiceAccountInfoId(account.getId());
    info.setSpreadsheetId("testSpreadSheetId");
    info.setType(googleSheetsApiCase.getType());
    info.setRange(googleSheetsApiCase.getRange());
    try {
      var saved = googleSpreadSheetInfoRepository.save(info);
      try {
        assertThat(googleSpreadSheetInfoRepository.findById(saved.getId())).isPresent();
      } finally {
        googleSpreadSheetInfoRepository.delete(saved);
      }
    } finally {
      googleIamServiceAccountInfoRepository.delete(account);
    }
  }
}

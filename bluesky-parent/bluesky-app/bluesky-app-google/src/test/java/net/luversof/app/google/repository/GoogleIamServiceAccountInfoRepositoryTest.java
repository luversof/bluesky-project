package net.luversof.app.google.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import net.luversof.GeneralTest;
import net.luversof.app.google.domain.GoogleIamServiceAccountInfo;

/** 저장 · 사용자로 찾기. 실제 사용자 행(TestConstant.USER_ID)은 건드리지 않고, 새 userId 로 넣고 지운다. */
public class GoogleIamServiceAccountInfoRepositoryTest implements GeneralTest {

  @Autowired private GoogleIamServiceAccountInfoRepository googleIamServiceAccountInfoRepository;

  @Test
  void 저장한_정보를_userId_로_찾는다() {
    GoogleIamServiceAccountInfo info = new GoogleIamServiceAccountInfo();
    info.setUserId(UUID.randomUUID());
    info.setKeyStr("testKeyStr");

    var saved = googleIamServiceAccountInfoRepository.save(info);
    try {
      assertThat(googleIamServiceAccountInfoRepository.findByUserId(info.getUserId()))
          .hasValueSatisfying(found -> assertThat(found.getId()).isEqualTo(saved.getId()));
    } finally {
      googleIamServiceAccountInfoRepository.delete(saved);
    }
  }
}

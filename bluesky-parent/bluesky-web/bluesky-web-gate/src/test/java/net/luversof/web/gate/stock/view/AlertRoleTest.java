package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 주식 화면의 알림 상자({@code .alert})는 보조기술에 전달되는 역할을 가진다 - 오류·경고는 {@code role="alert"}, 성공·안내는 {@code
 * role="status"}.
 *
 * <p>실측 2026-09-10(소스 스캔): .alert 12개 중 role 이 있는 것은 오류 화면 3개뿐이었다. POST 뒤 결과 배너(성공/오류), 시뮬레이터 안내,
 * 관리 경고가 role 없이 그려져 화면 읽기 프로그램은 결과가 나온 줄 몰랐다.
 */
class AlertRoleTest {

  private static final Path JTE = Path.of("src/main/jte/stock");
  private static final Path ALERT = Path.of("src/main/jte/_components/alert.jte");

  /** 2026-12-12 부터 알림 상자는 공용 부품(_components/alert)만 그린다 - 역할은 부품이 tone 으로 정한다. */
  @Test
  void 모든_알림_상자는_alert_또는_status_역할을_가진다() throws IOException {
    assertThat(Files.readString(ALERT, StandardCharsets.UTF_8))
        .as("오류 · 경고는 alert, 나머지는 status")
        .contains(
            "role=\"${\"error\".equals(tone) || \"warning\".equals(tone) ? \"alert\" : \"status\"}\"");
    int alerts = 0;
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        alerts +=
            Files.readString(p, StandardCharsets.UTF_8)
                    .split("@template\\._components\\.alert\\(", -1)
                    .length
                - 1;
      }
    }
    assertThat(alerts).as("알림 상자를 하나도 못 찾았다").isGreaterThanOrEqualTo(12);
  }
}

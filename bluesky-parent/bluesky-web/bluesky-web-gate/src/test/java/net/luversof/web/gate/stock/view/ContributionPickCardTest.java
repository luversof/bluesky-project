package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 자리별 적립 추천은 월배당 ETF 의 이번 매수 탭 한 곳에만 있다(2026-12-23). 예전에는 시뮬레이터 월배당 탭에도 같은 카드가 있어 두 화면을 번갈아 봐야 했다.
 */
class ContributionPickCardTest {

  private static final Path PAGE = Path.of("src/main/jte/stock/monthlyEtf.jte");

  private static final Path SIMULATOR =
      Path.of("src/main/jte/stock/fragments/monthlyDividendSimulator.jte");

  private String read(Path path) throws IOException {
    assertThat(path).as("파일이 옮겨졌거나 사라졌다: " + path).exists();
    return Files.readString(path, StandardCharsets.UTF_8);
  }

  @Test
  void 시뮬레이터는_카드_대신_이번_매수로_가는_길을_준다() throws IOException {
    assertThat(read(SIMULATOR))
        .contains("href=\"/stock/monthly-etf?view=contribution\"")
        .doesNotContain("contributionCompare(")
        .doesNotContain("recordDateBuyBy(");
  }

  @Test
  void 카드가_근거와_매수_마감을_함께_적는다() throws IOException {
    assertThat(read(PAGE))
        .as("연배당과 분배금 추세를 함께 적어야 한다")
        .contains("stock.simulator.monthly.contribution.basis")
        .as("추세를 모르는 종목에 0% 를 적으면 안 된다")
        .contains("stock.simulator.monthly.contribution.trend.unknown")
        .contains("data-slot-buyby")
        .contains("data-slot-next");
  }

  @Test
  void 추천_문구가_두_로케일에_다_있다() throws IOException {
    String english = read(Path.of("src/main/resources/uiMessage.properties"));
    String korean = read(Path.of("src/main/resources/uiMessage_ko.properties"));

    for (String key :
        List.of(
            "stock.simulator.monthly.contribution.title",
            "stock.simulator.monthly.contribution.account.brokerage",
            "stock.simulator.monthly.contribution.account.pension",
            "stock.simulator.monthly.contribution.basis",
            "stock.simulator.monthly.contribution.trend.unknown")) {
      assertThat(english).as(key + " 가 영어 메시지에 없다").contains(key + " =");
      assertThat(korean).as(key + " 가 한글 메시지에 없다").contains(key + " =");
    }

    // 영어 파일에 한글·기호가 섞이면 편집기 코드페이지에서 깨진다.
    // 줄은 줄바꿈 종류와 상관없이 나눈다(\R) - "\r\n" 으로만 나누면 LF 작업 사본에서는 파일 전체가 한 줄이 되어 이 줄과 무관한 키의 글자까지 걸렸다
    // (2026-10-13: PoE 키의 → · ✓ 때문에 이 시험이 실패).
    for (String line : english.split("\\R")) {
      if (!line.contains("monthly.contribution")) {
        continue;
      }
      for (char c : line.toCharArray()) {
        assertThat((int) c).as("영어 메시지 줄에 ASCII 밖 글자가 있다: " + line).isLessThan(128);
      }
    }
  }
}

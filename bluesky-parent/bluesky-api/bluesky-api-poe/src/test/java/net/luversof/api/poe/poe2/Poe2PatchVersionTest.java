package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.luversof.api.poe.service.PoeRankingSeasons;

class Poe2PatchVersionTest {

  @Test
  void 패치_서버_주소에서_번호를_읽는다() {
    String kakao = "https://patch.poe2.kakaogames.com/production/patch/";
    assertThat(Poe2ExtractService.parsePatchUrl(kakao + "1.0.0.4.3/"))
        .containsExactly("1.0.0.4", "1.0.0.4.3");
    assertThat(Poe2ExtractService.parsePatchUrl(kakao + "0.5.5.4.2/"))
        .containsExactly("4.5.5.4", "0.5.5.4.2");
    assertThat(Poe2ExtractService.parsePatchUrl("https://patch-poe2.poecdn.com/patch/1.0.0.4/"))
        .containsExactly("1.0.0.4", null);
    assertThat(Poe2ExtractService.parsePatchUrl("none")).isNull();
  }

  @Test
  void 정식_1_0_시즌은_앞서_해보기_4_5_보다_새_것이다(@TempDir Path dir) throws IOException {
    for (String s : new String[] {"4.4", "1.0", "4.5", "1.1"}) {
      Files.writeString(dir.resolve(s + ".json"), "{}");
    }
    assertThat(new PoeRankingSeasons(dir).seasons()).containsExactly("1.1", "1.0", "4.5", "4.4");
  }
}

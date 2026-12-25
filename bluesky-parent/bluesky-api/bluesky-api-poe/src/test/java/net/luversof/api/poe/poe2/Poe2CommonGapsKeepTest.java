package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** 빌드가 이미 쓰는 보조 젬은 실빌드 4분의 3 이상이 쓸 때만 "지킬 젬", 안 쓰는 젬은 절반부터 "없는 것" 이다. */
class Poe2CommonGapsKeepTest {

  @Test
  void supportsUsedByMostBuildsAreKept() {
    var consensus = mock(Poe2NinjaService.Consensus.class);
    when(consensus.n()).thenReturn(8);
    when(consensus.supports())
        .thenReturn(
            Map.of(
                "Most Use", 7, "Half Use", 4, "Missing Half", 4, "Missing Few", 3, "New Name", 8));
    when(consensus.slotUniques()).thenReturn(Map.of());
    var ninja = mock(Poe2NinjaService.class);
    when(ninja.consensus("Amazon", "Ice Shot")).thenReturn(consensus);
    var data = mock(Poe2DataService.class);
    when(data.treeIndex()).thenReturn(mock(Poe2DataService.TreeIndex.class));
    // 코드에는 옛 이름으로 적힌 젬 — id 가 같으면 이미 쓰는 것이다
    var renamed = mock(Poe2.Gem.class);
    when(renamed.id()).thenReturn("Support3");
    when(data.gemByName("New Name")).thenReturn(java.util.Optional.of(renamed));

    var gaps =
        new Poe2CommonGapsService(null, ninja, data)
            .gapsFromXml(
                "<Build ascendClassName=\"Amazon\" mainSocketGroup=\"1\"/>"
                    + "<Skill mainActiveSkill=\"1\"><Gem nameSpec=\"Ice Shot\"/>"
                    + "<Gem nameSpec=\"Most Use\" gemId=\"Support1\"/>"
                    + "<Gem nameSpec=\"Old Name\" gemId=\"Support3\"/>"
                    + "<Gem nameSpec=\"Half Use\" gemId=\"Support2\"/></Skill>");

    assertThat(gaps.keeps())
        .extracting(Poe2CommonGapsService.Gap::name)
        .containsExactlyInAnyOrder("Most Use", "New Name");
    assertThat(gaps.supports())
        .extracting(Poe2CommonGapsService.Gap::name)
        .containsExactly("Missing Half");
  }
}

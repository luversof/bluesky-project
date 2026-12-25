package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class Poe2UniqueForListTest {

  private static final Poe2.Unique UNIQUE =
      new Poe2.Unique(
          "Bramblejack",
          null,
          "bramblejack",
          "Rusted Cuirass",
          null,
          "Body Armour",
          null,
          "armour",
          4,
          List.of(),
          List.of(),
          List.of(),
          List.of(),
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          List.of());

  private static final Poe2.BaseItem BASE =
      new Poe2.BaseItem(
          "Rusted Cuirass",
          null,
          "rusted-cuirass",
          "Body Armour",
          null,
          "armour",
          1,
          4,
          12,
          0,
          0,
          2,
          3,
          null,
          null,
          null,
          List.of(),
          List.of(),
          null,
          null,
          null,
          null,
          null,
          null);

  @Test
  void 목록에는_베이스의_요구_능력치를_싣고_키워드는_뺀다() {
    Poe2.Unique listed = UNIQUE.forList(BASE, false);
    assertThat(listed.reqStr()).isEqualTo(12);
    assertThat(listed.reqDex()).isZero();
    assertThat(listed.keywords()).isNull();
    assertThat(UNIQUE.forList(BASE, true).keywords()).isNotNull();
  }

  @Test
  void 베이스를_모르면_요구_능력치를_비운다() {
    assertThat(UNIQUE.forList(null, false).reqStr()).isNull();
  }
}

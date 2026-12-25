package net.luversof.web.gate.stock.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.ui.ExtendedModelMap;

import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesSummary;

/**
 * 기간 요약의 <b>모든</b> 값이 화면 모델까지 실리는지 본다.
 *
 * <p>요약에 필드를 늘리고 컨트롤러에서 모델에 넣는 것을 잊으면, 템플릿은 그 자리에 조용히 "계산 불가" 를 그린다. 그 화면은 <b>api-stock 이 값을 못 낸
 * 경우와 똑같이</b> 보이기 때문에, 원인을 백엔드에서 찾게 된다.
 *
 * <p>그래서 값 하나하나를 세는 대신 <b>record 성분 이름 전부</b>가 모델 키에 있는지 리플렉션으로 훑는다. 필드가 늘어나면 검사도 저절로 늘어난다.
 */
class PeriodSummaryModelKeyTest {

  /**
   * 요약 성분 이름과 모델 키가 다른 자리.
   *
   * <p>{@code growthRatePct} 는 화면에서 '자산 증가율' 이라 모델 키가 {@code periodReturnRatePct} 다. 이름을 맞추는 것이 더
   * 낫지만, 지금 바꾸면 템플릿·테스트가 함께 흔들리므로 예외로 적어 둔다.
   */
  private static final Map<String, String> RENAMED = Map.of("growthRatePct", "periodReturnRatePct");

  private StockAssetGrowthHtmxController controller() {
    StaticMessageSource messages = new StaticMessageSource();
    messages.setUseCodeAsDefaultMessage(true);
    return new StockAssetGrowthHtmxController(
        null, null, null, null, null, null, null, null, null, messages);
  }

  @Test
  void 요약의_모든_값이_모델에_실린다() {
    // 스프링 MVC 가 컨트롤러에 넘기는 Model 은 BindingAwareModelMap(= ExtendedModelMap) 이라 null 값을
    // 그대로 담는다. ConcurrentModel 로 검사하면 null 을 넣는 순간 키가 지워져 검사가 헛돈다.
    var model = new ExtendedModelMap();
    // 값이 아니라 '키가 있는지' 를 보므로 빈 요약으로 충분하다. 값 검증은 렌더 테스트가 한다.
    controller()
        .addPeriodSummaryAttributes(
            model,
            new TradeProfitTimeSeriesSummary(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null));

    List<String> missing = new ArrayList<>();
    for (RecordComponent component : TradeProfitTimeSeriesSummary.class.getRecordComponents()) {
      String key = RENAMED.getOrDefault(component.getName(), component.getName());
      if (!model.containsAttribute(key)) {
        missing.add(component.getName());
      }
    }

    assertThat(missing).as("모델에 넣지 않은 요약 값은 화면에서 '계산 불가' 로 보인다 - 백엔드가 못 낸 것과 구분되지 않는다").isEmpty();
  }

  /** 요약이 아예 없으면(계산 불가) 키는 있고 값이 null 이어야 한다. 키가 없으면 템플릿 기본값이 살아난다. */
  @Test
  void 요약이_없어도_키는_남는다() {
    var model = new ExtendedModelMap();

    controller().addPeriodSummaryAttributes(model, null);

    assertThat(model.containsAttribute("periodProfitRatePct")).isTrue();
    assertThat(model.getAttribute("periodProfitRatePct")).isNull();
  }

  private static net.luversof.web.gate.stock.dto.response.TradeProfitPeriodSummary row(
      String unit) {
    return new net.luversof.web.gate.stock.dto.response.TradeProfitPeriodSummary(
        unit, unit + " row", null, null, true, null);
  }

  /**
   * 달 단위 표를 낼 수 없으면 <b>까닭을 남긴다</b>.
   *
   * <p>실측 2026-09-03: 자산 성장의 기본 화면인 '전체'는 구간이 3년을 넘어 서버가 해 단위로 묶는데, 게이트가 달 단위만 싣도록 잠가 둬서 표가 통째로
   * 사라졌다 &mdash; 화면에서 기능을 찾을 수가 없었다. 버리는 판단은 옳으니 자리를 비우지 않는 것으로 고쳤다.
   */
  @Test
  void 해_단위로_묶이면_까닭을_남긴다() {
    assertThat(controller().periodBreakdownNote(List.of(row("YEAR"))))
        .as("말없이 버리면 화면에서 표를 찾을 수가 없다")
        .isEqualTo("stock.asset.growth.breakdown.yearly.note");
  }

  /** 달 단위 표가 실제로 나갈 때만 까닭을 비운다. 적으면 표 위에 군더더기가 남는다. */
  @Test
  void 표가_나가는_경우에만_까닭을_비운다() {
    assertThat(controller().periodBreakdownNote(List.of(row("MONTH"), row("MONTH")))).isEmpty();
  }

  /**
   * 표를 못 내는 나머지 경우도 자리를 남긴다.
   *
   * <p>실측 2026-09-11(자산 성장): 기록이 없는 기간 &middot; '이번달' &middot; '하루' 세 경우에 표와 함께 <b>H2 가 통째로</b> 사라져
   * 제목 차례가 H1 &rarr; H3 으로 건너뛰었다(axe heading-order, 라이트&middot;다크 각 1 건). '이번달' 은 프리셋 한 번이면 닿는 기본
   * 경로다. 예전 검사는 이 자리를 <b>빈 문자열로 못박아</b> 두고 있었다.
   */
  @Test
  void 표를_못_내면_까닭을_남긴다() {
    assertThat(controller().periodBreakdownNote(List.of(row("MONTH"))))
        .as("구간이 하나뿐이라 표를 안 그릴 때")
        .isEqualTo("stock.asset.growth.breakdown.single.note");
    assertThat(controller().periodBreakdownNote(List.of()))
        .as("기간에 기록이 없을 때")
        .isEqualTo("stock.asset.growth.breakdown.empty.note");
    assertThat(controller().periodBreakdownNote(null))
        .isEqualTo("stock.asset.growth.breakdown.empty.note");
  }

  /** 새 문구 두 개가 양 번들에 있어야 한다 - 없으면 화면에 키 이름이 그대로 나간다. */
  @Test
  void 두_번들_모두_문구를_가진다() throws java.io.IOException {
    for (String name : new String[] {"uiMessage.properties", "uiMessage_ko.properties"}) {
      String bundle =
          java.nio.file.Files.readString(
              java.nio.file.Path.of("src/main/resources/" + name),
              java.nio.charset.StandardCharsets.UTF_8);
      assertThat(bundle).contains("stock.asset.growth.breakdown.empty.note");
      assertThat(bundle).contains("stock.asset.growth.breakdown.single.note");
    }
  }
}

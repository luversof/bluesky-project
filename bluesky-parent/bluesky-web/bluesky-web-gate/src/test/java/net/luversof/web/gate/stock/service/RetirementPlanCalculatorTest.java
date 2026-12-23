package net.luversof.web.gate.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.service.RetirementPlanCalculator.Event;
import net.luversof.web.gate.stock.service.RetirementPlanCalculator.Input;
import net.luversof.web.gate.stock.service.RetirementPlanCalculator.Kind;
import net.luversof.web.gate.stock.service.RetirementPlanCalculator.Market;

/** 은퇴 계획 셈. 수치는 모두 지어낸 값. */
class RetirementPlanCalculatorTest {

  private static final YearMonth NOW = YearMonth.of(2030, 1);

  private static final Market FLAT = new Market("base", 0, 0);

  /** 2030-01 에 60세가 된 사람, 목표 70세, 연 생활비 1,200만 원, 수익률 0%. */
  private static Input input(
      double stockQuantity, double other, double reserved, double pension, Event... events) {
    return new Input(
        NOW,
        YearMonth.of(1970, 1),
        2,
        70,
        12_000_000,
        1_000_000,
        5_000_000,
        1_200_000,
        pension,
        65,
        0,
        stockQuantity,
        10_000,
        other,
        reserved,
        List.of(events));
  }

  private static Event event(int year, int month, Kind kind, double amount) {
    return new Event(YearMonth.of(year, month), kind, amount);
  }

  @Test
  void 생활비로_쓰다_바닥나는_달을_찾는다() {
    // 자산 700만 + 퇴직금 (500만 + 120만 x 1/12 = 510만) = 1,210만 -> 매달 100만씩 12달 내고 13달째 모자란다.
    YearMonth depleted =
        RetirementPlanCalculator.depletedAt(
            input(0, 7_000_000, 0, 0), FLAT, YearMonth.of(2030, 2), 12_000_000);

    assertThat(depleted).isEqualTo(YearMonth.of(2031, 2));
  }

  @Test
  void 늦게_퇴직할수록_쓸_수_있는_생활비가_늘고_그만큼_써도_유지된다() {
    Input input = input(0, 60_000_000, 0, 500_000);
    var result = RetirementPlanCalculator.calculate(input, List.of(FLAT));

    assertThat(result.rows()).hasSize(5);
    assertThat(result.rows().get(0).retireAt()).isEqualTo(YearMonth.of(2030, 2));
    var spending =
        result.rows().stream().map(row -> row.outcomes().get(0).maxAnnualSpending()).toList();
    assertThat(spending).isSorted().doesNotHaveDuplicates();
    YearMonth first = result.rows().get(0).retireAt();
    assertThat(RetirementPlanCalculator.depletedAt(input, FLAT, first, spending.get(0))).isNull();
    assertThat(RetirementPlanCalculator.depletedAt(input, FLAT, first, spending.get(0) + 100_000))
        .isNotNull();
  }

  @Test
  void 목표_나이가_된_뒤의_퇴직은_보지_않는다() {
    Input base = input(0, 0, 0, 0);
    assertThat(RetirementPlanCalculator.calculate(untilAge(base, 62), List.of(FLAT)).rows())
        .extracting(RetirementPlanCalculator.Row::retireAt)
        .containsExactly(YearMonth.of(2030, 2), YearMonth.of(2031, 2));

    var passed = RetirementPlanCalculator.calculate(untilAge(base, 60), List.of(FLAT));
    assertThat(passed.rows()).isEmpty();
    assertThat(passed.firstSafe()).isNull();
  }

  private static Input untilAge(Input input, int untilAge) {
    return new Input(
        input.now(),
        input.birth(),
        input.retireMonth(),
        untilAge,
        input.annualSpending(),
        input.monthlySaving(),
        input.severancePay(),
        input.severanceYearlyIncrease(),
        input.pensionMonthly(),
        input.pensionStartAge(),
        input.longTermReturnPct(),
        input.stockQuantity(),
        input.stockPrice(),
        input.otherValue(),
        input.reservedCash(),
        input.events());
  }

  @Test
  void 다음_달에_낼_돈은_이번_달에_판다() {
    var plan =
        RetirementPlanCalculator.salePlan(
            input(
                1_000,
                0,
                0,
                0,
                event(2030, 2, Kind.STOCK_SALE, 3_000_000),
                event(2030, 5, Kind.STOCK_SALE, 900_000)));

    assertThat(plan.phases())
        .extracting(
            RetirementPlanCalculator.SalePhase::from,
            RetirementPlanCalculator.SalePhase::to,
            RetirementPlanCalculator.SalePhase::monthlyAmount)
        .containsExactly(
            tuple(NOW, NOW, 3_000_000L),
            tuple(YearMonth.of(2030, 2), YearMonth.of(2030, 4), 300_000L));
  }

  @Test
  void 납부금은_정한_종목부터_쓰고_모자라면_다른_자산에서_낸다() {
    Event due = event(2030, 6, Kind.STOCK_SALE, 15_000_000);
    YearMonth retire = YearMonth.of(2034, 2);

    // 종목 1,000만 + 다른 자산 100만 + 저축 5달 500만 = 1,600만 >= 1,500만
    assertThat(
            RetirementPlanCalculator.depletedAt(
                input(1_000, 1_000_000, 0, 0, due), FLAT, retire, 0))
        .isNull();
    // 종목이 30% 내리면 1,300만이라 그 달에 모자란다
    assertThat(
            RetirementPlanCalculator.depletedAt(
                input(1_000, 1_000_000, 0, 0, due), new Market("drop", 30, 0), retire, 0))
        .isEqualTo(YearMonth.of(2030, 6));
  }

  @Test
  void 매도_일정은_모든_납부일_전달까지_돈을_마련한다() {
    var plan =
        RetirementPlanCalculator.salePlan(
            input(
                10_000,
                0,
                1_000_000,
                0,
                event(2030, 4, Kind.STOCK_SALE, 3_000_000),
                event(2030, 6, Kind.STOCK_SALE, 6_000_000),
                event(2030, 12, Kind.STOCK_SALE, 3_000_000),
                event(2030, 5, Kind.OUT, 99_000_000)));

    // 2~5월 800만(달마다 200만), 6~11월 300만(달마다 50만)
    assertThat(plan.phases()).hasSize(2);
    assertThat(plan.phases().get(0).to()).isEqualTo(YearMonth.of(2030, 5));
    assertThat(plan.phases().get(0).monthlyAmount()).isEqualTo(2_000_000);
    assertThat(plan.phases().get(1).monthlyAmount()).isEqualTo(500_000);
    assertThat(plan.phases().get(1).quantityLeft()).isEqualTo(10_000 - 1_100);
    assertThat(plan.total()).isEqualTo(11_000_000);
    assertThat(plan.requiredPrice()).isEqualTo(1_100);
    assertThat(plan.belowWarning()).isFalse();
  }

  @Test
  void 매달_팔_주식_수는_올림해_납부금이_모자라지_않는다() {
    var plan =
        RetirementPlanCalculator.salePlan(
            input(1_000, 0, 0, 0, event(2030, 4, Kind.STOCK_SALE, 2_007_000)));

    // 2 ~ 3월에 달마다 1,003,500원 = 100.35주. 100주씩이면 200만 원이라 7,000원이 모자란다
    assertThat(plan.phases()).hasSize(1);
    assertThat(plan.phases().get(0).monthlyQuantity()).isEqualTo(101);
    assertThat(plan.phases().get(0).quantityLeft()).as("1,000 - 101 x 2").isEqualTo(798);
  }

  @Test
  void 코앞의_납부금은_첫_달에_한꺼번에_팔고_낼_돈이_없으면_일정도_없다() {
    var plan =
        RetirementPlanCalculator.salePlan(
            input(100, 0, 0, 0, event(2030, 1, Kind.STOCK_SALE, 950_000)));

    assertThat(plan.phases()).hasSize(1);
    assertThat(plan.phases().get(0).from()).as("이번 달에 낼 돈은 이번 달에 판다").isEqualTo(NOW);
    assertThat(plan.phases().get(0).monthlyAmount()).isEqualTo(950_000);
    assertThat(plan.belowWarning()).as("필요 주가 9,500 x 1.1 > 지금 10,000").isTrue();
    assertThat(RetirementPlanCalculator.salePlan(input(100, 0, 0, 0))).isNull();
  }
}

package net.luversof.web.gate.stock.service;

import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 은퇴 계획 셈. 해마다 퇴직한다고 가정하고 달 단위로 자산을 굴려 언제 바닥나는지 본다. 금액은 모두 오늘 물가, 수익률은 물가를 뺀 값이다.
 *
 * <p>시장 가정(종목 하락 · 그 밖의 자산 수익률)은 마지막 큰돈 날짜까지만 쓰고, 그 뒤에는 장기 수익률을 쓴다. 종목 하락은 지금 한 번에 일어난다고 본다 - 서서히
 * 내리는 것보다 나쁜 쪽이다.
 *
 * <p>넣지 않은 것: 연금계좌 · 퇴직금의 인출 나이 제한, 매도 비용, 세금.
 */
public final class RetirementPlanCalculator {

  /** 퇴직 시점을 몇 해 펼쳐 볼지. */
  static final int RETIRE_CHOICES = 5;

  /** 주가가 필요 주가의 이 배수 아래면 경고한다. */
  static final double PRICE_MARGIN = 1.1;

  private static final long SPENDING_STEP = 100_000;

  private RetirementPlanCalculator() {}

  public enum Kind {
    STOCK_SALE,
    OUT,
    IN
  }

  public record Event(YearMonth month, Kind kind, double amount) {}

  /**
   * @param now 이번 달. 저축 · 생활비는 다음 달부터 센다
   * @param stockQuantity 납부금을 낼 때 파는 종목의 수량. 종목을 고르지 않았으면 0
   * @param otherValue 그 종목을 뺀 나머지 주식 · ETF
   * @param reservedCash 납부금으로 이미 마련해 둔 현금
   */
  public record Input(
      YearMonth now,
      YearMonth birth,
      int retireMonth,
      int untilAge,
      double annualSpending,
      double monthlySaving,
      double severancePay,
      double severanceYearlyIncrease,
      double pensionMonthly,
      int pensionStartAge,
      double longTermReturnPct,
      double stockQuantity,
      double stockPrice,
      double otherValue,
      double reservedCash,
      List<Event> events) {}

  /** 시장 가정. stockDropPct 는 양수(30 = 30% 하락). */
  public record Market(String code, double stockDropPct, double otherReturnPct) {}

  /**
   * @param depletedAge 돈이 바닥나는 나이. 목표 나이까지 남으면 null
   * @param shortBeforeLastEvent 마지막 큰돈 날짜 전에 모자라는지(납부를 못 한다)
   * @param maxAnnualSpending 목표 나이까지 유지되는 연 생활비(10만 원 단위 내림)
   */
  public record Outcome(
      String marketCode,
      Integer depletedAge,
      boolean shortBeforeLastEvent,
      long maxAnnualSpending) {}

  public record Row(YearMonth retireAt, int age, List<Outcome> outcomes) {

    public boolean safe() {
      return outcomes.stream().allMatch(outcome -> outcome.depletedAge() == null);
    }
  }

  /** 매도 일정 한 구간. 이 기간에 매달 같은 금액을 판다. */
  public record SalePhase(
      YearMonth from,
      YearMonth to,
      long monthlyAmount,
      double monthlyQuantity,
      double quantityLeft) {}

  /**
   * @param total 앞으로 종목을 팔아 낼 돈에서 마련해 둔 현금을 뺀 값
   * @param requiredPrice 남은 수량으로 total 을 만들 수 있는 최저 주가
   */
  public record SalePlan(
      long total,
      long requiredPrice,
      long warningPrice,
      boolean belowWarning,
      List<SalePhase> phases) {}

  /**
   * @param rows 목표 나이가 되기 전의 퇴직 시점만. 없으면 빈 목록
   * @param firstSafe 모든 시장 가정에서 목표 나이까지 유지되는 가장 이른 퇴직. 없으면 null
   */
  public record Result(List<Row> rows, YearMonth firstSafe, SalePlan salePlan) {}

  public static Result calculate(Input input, List<Market> markets) {
    List<Row> rows = new ArrayList<>();
    YearMonth first = YearMonth.of(input.now().getYear(), input.retireMonth());
    if (!first.isAfter(input.now())) {
      first = first.plusYears(1);
    }
    // 목표 나이 뒤의 퇴직은 생활비를 한 번도 빼지 않아 늘 "유지" 로 나왔다
    YearMonth end = input.birth().plusYears(input.untilAge());
    for (int i = 0; i < RETIRE_CHOICES && first.plusYears(i).isBefore(end); i++) {
      YearMonth at = first.plusYears(i);
      rows.add(
          new Row(
              at,
              age(input, at),
              markets.stream().map(market -> outcome(input, market, at)).toList()));
    }
    YearMonth firstSafe =
        rows.stream().filter(Row::safe).map(Row::retireAt).findFirst().orElse(null);
    return new Result(rows, firstSafe, salePlan(input));
  }

  private static int age(Input input, YearMonth at) {
    return (int) ChronoUnit.YEARS.between(input.birth(), at);
  }

  private static Outcome outcome(Input input, Market market, YearMonth retireAt) {
    YearMonth depleted = depletedAt(input, market, retireAt, input.annualSpending());
    YearMonth last = lastEvent(input);
    return new Outcome(
        market.code(),
        depleted == null ? null : age(input, depleted),
        depleted != null && last != null && !depleted.isAfter(last),
        maxSpending(input, market, retireAt));
  }

  /** 생활비가 늘수록 일찍 바닥나므로 이분 탐색한다. */
  private static long maxSpending(Input input, Market market, YearMonth retireAt) {
    long low = 0;
    long high = 100_000; // 10만 원 단위로 연 100억 원까지
    while (low < high) {
      long mid = (low + high + 1) / 2;
      if (depletedAt(input, market, retireAt, (double) mid * SPENDING_STEP) == null) {
        low = mid;
      } else {
        high = mid - 1;
      }
    }
    return low * SPENDING_STEP;
  }

  /** 낼 돈을 다 못 내는 첫 달. 목표 나이까지 버티면 null. */
  static YearMonth depletedAt(
      Input input, Market market, YearMonth retireAt, double annualSpending) {
    double stock = input.stockQuantity() * input.stockPrice() * (1 - market.stockDropPct() / 100);
    double other = input.otherValue() + input.reservedCash();
    double marketGrowth = monthlyGrowth(market.otherReturnPct());
    double longGrowth = monthlyGrowth(input.longTermReturnPct());
    YearMonth last = lastEvent(input);
    YearMonth pensionFrom = input.birth().plusYears(input.pensionStartAge()).plusMonths(1);
    YearMonth end = input.birth().plusYears(input.untilAge());
    for (YearMonth month = input.now(); month.isBefore(end); month = month.plusMonths(1)) {
      double pay = 0;
      if (month.isAfter(input.now())) {
        boolean transition = last != null && !month.isAfter(last);
        other *= transition ? marketGrowth : longGrowth;
        stock *= transition ? 1 : longGrowth;
        if (month.isBefore(retireAt)) {
          other += input.monthlySaving();
        } else {
          pay += annualSpending / 12;
        }
        if (month.equals(retireAt)) {
          other +=
              input.severancePay()
                  + input.severanceYearlyIncrease()
                      * ChronoUnit.MONTHS.between(input.now(), retireAt)
                      / 12;
        }
        if (!month.isBefore(pensionFrom)) {
          other += input.pensionMonthly();
        }
      }
      double stockSale = 0;
      for (Event event : input.events()) {
        if (event.month().equals(month)) {
          switch (event.kind()) {
            case IN -> other += event.amount();
            case OUT -> pay += event.amount();
            case STOCK_SALE -> stockSale += event.amount();
          }
        }
      }
      // 정한 재원부터 쓰고, 모자라면 다른 쪽에서 낸다.
      stock -= stockSale;
      other -= pay;
      if (stock < 0) {
        other += stock;
        stock = 0;
      }
      if (other < 0) {
        stock += other;
        other = 0;
      }
      if (stock < -0.5) {
        return month;
      }
      stock = Math.max(0, stock);
    }
    return null;
  }

  private static double monthlyGrowth(double annualPct) {
    return Math.pow(1 + annualPct / 100, 1.0 / 12);
  }

  private static YearMonth lastEvent(Input input) {
    return input.events().stream().map(Event::month).max(YearMonth::compareTo).orElse(null);
  }

  /**
   * 납부 달 전달까지 돈이 마련되도록 매달 팔 금액. 앞에서부터 "그 날짜까지 필요한 평균 금액" 이 가장 큰 납부일을 골라 한 구간으로 잡는다. 어느 납부일도 늦지 않으면서
   * 구간이 바뀔수록 금액이 늘지 않는다. 다음 달부터 팔되, 다음 달 안에 낼 돈이 있으면 이번 달부터 판다.
   *
   * @return 팔아 낼 돈이 없거나 종목 · 시세를 모르면 null
   */
  static SalePlan salePlan(Input input) {
    List<Event> sales =
        input.events().stream()
            .filter(event -> event.kind() == Kind.STOCK_SALE)
            .sorted(Comparator.comparing(Event::month))
            .toList();
    double due = sales.stream().mapToDouble(Event::amount).sum();
    double total = due - input.reservedCash();
    if (total <= 0 || input.stockQuantity() <= 0 || input.stockPrice() <= 0) {
      return null;
    }
    List<SalePhase> phases = new ArrayList<>();
    YearMonth next = input.now().plusMonths(1);
    YearMonth from = sales.get(0).month().isAfter(next) ? next : input.now();
    double raised = input.reservedCash();
    double sold = 0;
    while (raised < due - 1) {
      double needed = 0;
      double best = 0;
      YearMonth bestTo = from;
      for (Event sale : sales) {
        needed += sale.amount();
        YearMonth to = sale.month().minusMonths(1);
        if (to.isBefore(from)) {
          to = from; // 이번 달에 낼 돈은 이번 달에 한꺼번에 판다
        }
        double monthly = (needed - raised) / (ChronoUnit.MONTHS.between(from, to) + 1);
        if (monthly > 0 && monthly >= best) {
          best = monthly;
          bestTo = to;
        }
      }
      long months = ChronoUnit.MONTHS.between(from, bestTo) + 1;
      raised += best * months;
      // 한 주 단위로만 팔 수 있어 올린다 - 반올림하면 납부금이 모자란다. 1e-6 은 딱 떨어지는 수가 실수 오차로 한 주 늘지 않게 한다.
      double monthlyQuantity = Math.ceil(best / input.stockPrice() - 1e-6);
      sold += monthlyQuantity * months;
      phases.add(
          new SalePhase(
              from,
              bestTo,
              (long) Math.ceil(best),
              monthlyQuantity,
              Math.max(0, input.stockQuantity() - sold)));
      from = bestTo.plusMonths(1);
    }
    double required = total / input.stockQuantity();
    double warning = required * PRICE_MARGIN;
    return new SalePlan(
        (long) Math.ceil(total),
        (long) Math.ceil(required),
        (long) Math.ceil(warning),
        input.stockPrice() < warning,
        phases);
  }
}

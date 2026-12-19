package net.luversof.web.gate.stock.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;

import net.luversof.web.gate.stock.dto.request.RetirementPlanForm;
import net.luversof.web.gate.stock.dto.response.HoldingsSnapshotItem;
import net.luversof.web.gate.stock.httpexchange.RetirementPlanClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;

/** 시뮬레이터 "은퇴 계획" 탭의 모델. 저장한 계획과 지금 보유 자산으로 셈한다. */
@Component
public class RetirementPlanSupport {

  private static final Logger log = LoggerFactory.getLogger(RetirementPlanSupport.class);

  @Autowired private RetirementPlanClient retirementPlanClient;

  @Autowired private TradeProfitClient tradeProfitClient;

  /**
   * @param plan 저장한 계획. 저장한 적이 없으면 빈 양식, 조회에 실패하면 null - 빈 양식을 저장해 계획을 덮는 일이 없도록 양식을 그리지 않는다
   * @param saved 저장한 계획이 있는지
   * @param holdings 지금 보유 종목(평가액 큰 순). 조회에 실패하면 null
   * @param result 셈 결과. 계획이나 보유 자산이 없으면 null
   */
  public record View(
      RetirementPlanForm plan,
      boolean saved,
      List<HoldingsSnapshotItem> holdings,
      BigDecimal totalValue,
      RetirementPlanCalculator.Result result) {

    /** 저장에 실패한 입력으로 양식을 채운다. 저장되지 않은 값이라 셈 결과는 내지 않는다. */
    public View withDraft(RetirementPlanForm draft) {
      return new View(draft, saved, holdings, totalValue, null);
    }
  }

  public View load(UUID userId) {
    RetirementPlanForm plan;
    try {
      plan = retirementPlanClient.find(userId);
    } catch (RuntimeException e) {
      log.warn("retirement plan load failed", e);
      return new View(null, false, null, null, null);
    }
    LocalDate today = LocalDate.now(DividendTaxReportSupport.TAX_ZONE);
    return view(plan, holdings(userId, today), today);
  }

  private List<HoldingsSnapshotItem> holdings(UUID userId, LocalDate today) {
    var params = new LinkedMultiValueMap<String, String>();
    params.add("userId", userId.toString());
    params.add("date", today.toString());
    params.add("timeZone", DividendTaxReportSupport.TAX_ZONE.getId());
    try {
      List<HoldingsSnapshotItem> items = tradeProfitClient.holdingsSnapshot(params);
      return items == null
          ? List.of()
          : items.stream()
              .sorted(Comparator.comparing(RetirementPlanSupport::value).reversed())
              .toList();
    } catch (RuntimeException e) {
      log.warn("retirement plan holdings load failed", e);
      return null;
    }
  }

  static View view(RetirementPlanForm plan, List<HoldingsSnapshotItem> holdings, LocalDate today) {
    BigDecimal total =
        holdings == null
            ? null
            : holdings.stream()
                .map(RetirementPlanSupport::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    if (plan == null) {
      return new View(new RetirementPlanForm(), false, holdings, total, null);
    }
    return new View(
        plan,
        true,
        holdings,
        total,
        holdings == null ? null : calculate(plan, holdings, total, today));
  }

  private static RetirementPlanCalculator.Result calculate(
      RetirementPlanForm plan,
      List<HoldingsSnapshotItem> holdings,
      BigDecimal total,
      LocalDate today) {
    HoldingsSnapshotItem stock =
        holdings.stream()
            .filter(item -> item.stockItemId().equals(plan.getFundingStockItemId()))
            .findFirst()
            .orElse(null);
    var input =
        new RetirementPlanCalculator.Input(
            YearMonth.from(today),
            YearMonth.from(plan.getBirthDate()),
            plan.getRetireMonth(),
            plan.getUntilAge(),
            number(plan.getAnnualSpending()),
            number(plan.getMonthlySaving()),
            number(plan.getSeverancePay()),
            number(plan.getSeveranceYearlyIncrease()),
            number(plan.getPensionMonthly()),
            plan.getPensionStartAge(),
            number(plan.getRealReturnPct()),
            stock == null ? 0 : number(stock.quantity()),
            stock == null ? 0 : number(stock.priceAtDate()),
            total.subtract(value(stock)).doubleValue(),
            number(plan.getReservedCash()),
            // 지난 일정은 이미 낸(받은) 돈이라 지금 자산에 들어 있다.
            plan.getEvents().stream()
                .filter(event -> !event.getEventDate().isBefore(today))
                .map(event ->
                    new RetirementPlanCalculator.Event(
                        YearMonth.from(event.getEventDate()),
                        RetirementPlanCalculator.Kind.valueOf(event.getKind()),
                        number(event.getAmount())))
                .toList());
    double drop = number(plan.getStockDropPct());
    return RetirementPlanCalculator.calculate(
        input,
        List.of(
            new RetirementPlanCalculator.Market("base", 0, 0),
            new RetirementPlanCalculator.Market("drop", drop, 0),
            new RetirementPlanCalculator.Market("bad", drop, number(plan.getBadOtherReturnPct()))));
  }

  private static BigDecimal value(HoldingsSnapshotItem item) {
    return item == null || item.value() == null ? BigDecimal.ZERO : item.value();
  }

  private static double number(BigDecimal value) {
    return value == null ? 0 : value.doubleValue();
  }
}

package net.luversof.api.stock.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import net.luversof.api.stock.constant.StockErrorCode;
import net.luversof.api.stock.domain.RetirementPlan;
import net.luversof.api.stock.domain.RetirementPlanEvent;
import net.luversof.api.stock.repository.RetirementPlanRepository;
import net.luversof.api.stock.web.dto.RetirementPlanData;

/** 은퇴 계획 입력값. 사용자마다 한 건이다. 계산은 화면(gate)이 최신 보유 자산으로 한다. */
@Service
public class RetirementPlanService {

  static final int MAX_EVENTS = 50;

  static final int MAX_NAME_LENGTH = 100;

  @Autowired private RetirementPlanRepository retirementPlanRepository;

  public Optional<RetirementPlanData> find(UUID userId) {
    if (userId == null) {
      StockErrorCode.INVALID_USER_ID.throwException();
    }
    return retirementPlanRepository.findByUserId(userId).map(RetirementPlanService::toData);
  }

  /** 줄과 사건 목록을 함께 바꾼다 - 중간에 실패하면 사건만 지워진 채 남지 않게 한 트랜잭션으로 묶는다. */
  @Transactional
  public RetirementPlanData upsert(RetirementPlanData request) {
    if (request == null || request.userId() == null) {
      StockErrorCode.INVALID_USER_ID.throwException();
    }
    validate(request);
    RetirementPlan row =
        retirementPlanRepository.findByUserId(request.userId()).orElseGet(RetirementPlan::new);
    row.setUserId(request.userId());
    row.setBirthDate(request.birthDate());
    row.setRetireMonth(request.retireMonth());
    row.setUntilAge(request.untilAge());
    row.setAnnualSpending(request.annualSpending());
    row.setMonthlySaving(request.monthlySaving());
    row.setSeverancePay(request.severancePay());
    row.setSeveranceYearlyIncrease(request.severanceYearlyIncrease());
    row.setPensionMonthly(request.pensionMonthly());
    row.setPensionStartAge(request.pensionStartAge());
    row.setRealReturnPct(request.realReturnPct());
    row.setFundingStockItemId(request.fundingStockItemId());
    row.setReservedCash(request.reservedCash());
    row.setStockDropPct(request.stockDropPct());
    row.setBadOtherReturnPct(request.badOtherReturnPct());
    row.setEvents(new ArrayList<>(events(request)));
    return toData(retirementPlanRepository.save(row));
  }

  private static void validate(RetirementPlanData request) {
    require(request.birthDate() != null, "birthDate is required");
    requireRange(request.retireMonth(), 1, 12, "retireMonth");
    requireRange(request.untilAge(), 60, 120, "untilAge");
    requireRange(request.pensionStartAge(), 55, 75, "pensionStartAge");
    require(request.annualSpending() != null, "annualSpending is required");
    requireNonNegative(request.annualSpending(), "annualSpending");
    requireNonNegative(request.monthlySaving(), "monthlySaving");
    requireNonNegative(request.severancePay(), "severancePay");
    requireNonNegative(request.severanceYearlyIncrease(), "severanceYearlyIncrease");
    requireNonNegative(request.pensionMonthly(), "pensionMonthly");
    requireNonNegative(request.reservedCash(), "reservedCash");
    requirePct(request.realReturnPct(), -50, 50, "realReturnPct");
    requirePct(request.stockDropPct(), 0, 100, "stockDropPct");
    requirePct(request.badOtherReturnPct(), -90, 50, "badOtherReturnPct");
    require(events(request).size() <= MAX_EVENTS, "too many events");
    for (RetirementPlanEvent event : events(request)) {
      require(
          event != null
              && event.eventDate() != null
              && event.kind() != null
              && event.amount() != null
              && event.amount().signum() > 0,
          "event needs eventDate, kind and a positive amount");
      require(
          event.name() == null || event.name().length() <= MAX_NAME_LENGTH,
          "event name is too long");
    }
  }

  private static List<RetirementPlanEvent> events(RetirementPlanData request) {
    return request.events() == null ? List.of() : request.events();
  }

  private static void requireNonNegative(BigDecimal value, String name) {
    require(value == null || value.signum() >= 0, name + " must not be negative");
  }

  private static void requireRange(Integer value, int min, int max, String name) {
    require(value != null && value >= min && value <= max, name + " must be " + min + ".." + max);
  }

  private static void requirePct(BigDecimal value, int min, int max, String name) {
    require(
        value == null
            || (value.compareTo(BigDecimal.valueOf(min)) >= 0
                && value.compareTo(BigDecimal.valueOf(max)) <= 0),
        name + " must be " + min + ".." + max);
  }

  private static void require(boolean valid, String message) {
    if (!valid) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
  }

  private static RetirementPlanData toData(RetirementPlan row) {
    return new RetirementPlanData(
        row.getUserId(),
        row.getBirthDate(),
        row.getRetireMonth(),
        row.getUntilAge(),
        row.getAnnualSpending(),
        row.getMonthlySaving(),
        row.getSeverancePay(),
        row.getSeveranceYearlyIncrease(),
        row.getPensionMonthly(),
        row.getPensionStartAge(),
        row.getRealReturnPct(),
        row.getFundingStockItemId(),
        row.getReservedCash(),
        row.getStockDropPct(),
        row.getBadOtherReturnPct(),
        List.copyOf(row.getEvents()));
  }
}

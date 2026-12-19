package net.luversof.api.stock.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import net.luversof.api.stock.domain.RetirementPlanEvent;

/** 은퇴 계획. 조회 응답과 저장 요청이 같은 모양이고, 저장은 보낸 값으로 통째로 덮는다. */
public record RetirementPlanData(
    UUID userId,
    LocalDate birthDate,
    Integer retireMonth,
    Integer untilAge,
    BigDecimal annualSpending,
    BigDecimal monthlySaving,
    BigDecimal severancePay,
    BigDecimal severanceYearlyIncrease,
    BigDecimal pensionMonthly,
    Integer pensionStartAge,
    BigDecimal realReturnPct,
    UUID fundingStockItemId,
    BigDecimal reservedCash,
    BigDecimal stockDropPct,
    BigDecimal badOtherReturnPct,
    List<RetirementPlanEvent> events) {}

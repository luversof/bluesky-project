package net.luversof.web.gate.stock.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 귀속연도 배당 종소세 신고 자료(api-stock {@code /api/dividendTaxReport} 응답 그대로). 구분 · 추천은 문자열로 받는다 - api 가 값을
 * 더해도 화면이 깨지지 않게.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DividendTaxReport(
    int year,
    boolean inProgress,
    boolean ruleSupported,
    boolean highDividendRule,
    BigDecimal generalTaxable,
    BigDecimal highDividendTaxable,
    BigDecimal deferredGross,
    BigDecimal withheldTax,
    BigDecimal otherIncomeTaxBase,
    BigDecimal otherFinancialIncome,
    long unknownTaxableCount,
    Scenario withoutSeparation,
    Scenario withSeparation,
    String recommendation,
    List<Row> rows,
    BigDecimal otherNonWageIncome,
    HealthInsurance healthInsurance) {

  public static final String NONE_NEEDED = "NONE_NEEDED";
  public static final String WITH = "WITH";
  public static final String WITHOUT = "WITHOUT";

  /** 화면 기준으로 쓸 시나리오: 신청이 유리하면 신청, 아니면 신청 안 함. */
  public Scenario chosen() {
    return WITH.equals(recommendation) && withSeparation != null
        ? withSeparation
        : withoutSeparation;
  }

  /** 분리과세를 신청하면 5월에 덜 내는 세금(지방세 포함). 신청이 유리하지 않거나 어느 쪽이든 계산할 수 없으면 null. */
  public BigDecimal separationSaving() {
    if (!WITH.equals(recommendation)
        || withSeparation == null
        || withoutSeparation == null
        || withSeparation.additionalTotalTax() == null
        || withoutSeparation.additionalTotalTax() == null) {
      return null;
    }
    BigDecimal saving =
        withoutSeparation.additionalTotalTax().subtract(withSeparation.additionalTotalTax());
    return saving.signum() > 0 ? saving : null;
  }

  /** 과세 계좌 종목 하나(계좌를 합친 값) - 계산 과정의 종목별 구성 표. */
  public record StockTotal(
      String stockItemName, String category, BigDecimal taxableAmount, boolean grossUpEligible) {}

  /** 과세 계좌 배당을 종목 · 구분별로 합친다. Gross-up 대상 먼저, 그다음 과세 금액이 큰 차례. */
  public List<StockTotal> taxableStocks() {
    if (rows == null) {
      return List.of();
    }
    java.util.Map<String, StockTotal> totals = new java.util.LinkedHashMap<>();
    for (Row r : rows) {
      if ("DEFERRED".equals(r.category())) {
        continue;
      }
      String key = r.stockItemId() + "|" + r.category();
      BigDecimal taxable = r.taxableAmount() == null ? BigDecimal.ZERO : r.taxableAmount();
      StockTotal prev = totals.get(key);
      totals.put(
          key,
          new StockTotal(
              r.stockItemName(),
              r.category(),
              prev == null ? taxable : prev.taxableAmount().add(taxable),
              r.grossUpEligible()));
    }
    return totals.values().stream()
        .sorted(
            java.util.Comparator.comparing(StockTotal::grossUpEligible)
                .reversed()
                .thenComparing(StockTotal::taxableAmount, java.util.Comparator.reverseOrder()))
        .toList();
  }

  /** 내역 줄의 세전 합. category 가 null 이면 전체(총 배당). */
  public BigDecimal grossOf(String category) {
    return sum(category, Row::grossAmount);
  }

  /** 내역 줄의 과세금액 합. category 가 null 이면 전체. */
  public BigDecimal taxableOf(String category) {
    return sum(category, Row::taxableAmount);
  }

  private BigDecimal sum(String category, java.util.function.Function<Row, BigDecimal> value) {
    if (rows == null) {
      return BigDecimal.ZERO;
    }
    return rows.stream()
        .filter(r -> category == null || category.equals(r.category()))
        .map(value)
        .filter(java.util.Objects::nonNull)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Scenario(
      BigDecimal financialIncome,
      boolean comprehensive,
      BigDecimal excess,
      BigDecimal grossUp,
      BigDecimal highDividendSeparateTax,
      BigDecimal additionalNationalTax,
      BigDecimal additionalTotalTax,
      boolean isaRestricted,
      Detail detail) {}

  /** 시나리오 금액들의 계산 과정(api-stock DividendTaxReport.Detail). 모르는 칸은 null. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Detail(
      BigDecimal grossUpEligible,
      BigDecimal grossUpBase,
      BigDecimal grossUpRate,
      List<Slice> separatedSlices,
      BigDecimal separatedWithheld,
      BigDecimal separatedExtra,
      BigDecimal thresholdTax,
      BasicTax combinedTax,
      BasicTax otherTax,
      BigDecimal financialWithheld,
      BigDecimal financialExtra,
      BigDecimal localTax) {}

  /**
   * 직장가입자 소득월액보험료(api-stock DividendTaxReport.HealthInsurance). 분리과세분 제외 경우가 없으면 withoutHigh 는
   * null.
   */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record HealthInsurance(
      int chargeFromYear,
      BigDecimal rate,
      BigDecimal longTermCareRatio,
      boolean rateEstimated,
      Premium withHigh,
      Premium withoutHigh) {}

  /** 한 경우의 소득월액보험료. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Premium(
      BigDecimal financialIncome,
      boolean financialCounted,
      BigDecimal otherNonWageIncome,
      BigDecimal nonWageIncome,
      BigDecimal excess,
      BigDecimal monthlyPremium,
      BigDecimal monthlyLongTermCare,
      BigDecimal annualTotal) {}

  /** 기본세율 산출세액: 과세표준 x 세율 - 누진공제. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record BasicTax(BigDecimal base, int rate, BigDecimal deduction, BigDecimal tax) {}

  /** 누진 구간 하나의 몫과 세율, 세액. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Slice(BigDecimal amount, int rate, BigDecimal tax) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Row(
      UUID accountId,
      UUID stockItemId,
      String stockItemName,
      String category,
      BigDecimal grossAmount,
      BigDecimal taxableAmount,
      BigDecimal tax,
      long count,
      boolean grossUpEligible) {}
}

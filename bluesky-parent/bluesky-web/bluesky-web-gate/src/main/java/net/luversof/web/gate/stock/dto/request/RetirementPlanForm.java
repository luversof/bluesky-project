package net.luversof.web.gate.stock.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** 은퇴 계획. 화면 입력 양식이자 api-stock 의 조회 응답 · 저장 요청. 개인 금액은 DB 에만 있다 - 여기에 기본 금액을 두지 않는다. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class RetirementPlanForm {

  /** 지정 종목을 팔아 내는 돈 · 그 밖의 자산에서 내는 돈 · 들어오는 돈. */
  public static final List<String> KINDS = List.of("STOCK_SALE", "OUT", "IN");

  private UUID userId;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate birthDate;

  private Integer retireMonth;

  private Integer untilAge;

  private BigDecimal annualSpending;

  private BigDecimal monthlySaving;

  private BigDecimal severancePay;

  private BigDecimal severanceYearlyIncrease;

  private BigDecimal pensionMonthly;

  private Integer pensionStartAge;

  private BigDecimal realReturnPct;

  private UUID fundingStockItemId;

  private BigDecimal reservedCash;

  private BigDecimal stockDropPct;

  private BigDecimal badOtherReturnPct;

  private List<Event> events = new ArrayList<>();

  public UUID getUserId() {
    return userId;
  }

  public void setUserId(UUID userId) {
    this.userId = userId;
  }

  public LocalDate getBirthDate() {
    return birthDate;
  }

  public void setBirthDate(LocalDate birthDate) {
    this.birthDate = birthDate;
  }

  public Integer getRetireMonth() {
    return retireMonth;
  }

  public void setRetireMonth(Integer retireMonth) {
    this.retireMonth = retireMonth;
  }

  public Integer getUntilAge() {
    return untilAge;
  }

  public void setUntilAge(Integer untilAge) {
    this.untilAge = untilAge;
  }

  public BigDecimal getAnnualSpending() {
    return annualSpending;
  }

  public void setAnnualSpending(BigDecimal annualSpending) {
    this.annualSpending = annualSpending;
  }

  public BigDecimal getMonthlySaving() {
    return monthlySaving;
  }

  public void setMonthlySaving(BigDecimal monthlySaving) {
    this.monthlySaving = monthlySaving;
  }

  public BigDecimal getSeverancePay() {
    return severancePay;
  }

  public void setSeverancePay(BigDecimal severancePay) {
    this.severancePay = severancePay;
  }

  public BigDecimal getSeveranceYearlyIncrease() {
    return severanceYearlyIncrease;
  }

  public void setSeveranceYearlyIncrease(BigDecimal severanceYearlyIncrease) {
    this.severanceYearlyIncrease = severanceYearlyIncrease;
  }

  public BigDecimal getPensionMonthly() {
    return pensionMonthly;
  }

  public void setPensionMonthly(BigDecimal pensionMonthly) {
    this.pensionMonthly = pensionMonthly;
  }

  public Integer getPensionStartAge() {
    return pensionStartAge;
  }

  public void setPensionStartAge(Integer pensionStartAge) {
    this.pensionStartAge = pensionStartAge;
  }

  public BigDecimal getRealReturnPct() {
    return realReturnPct;
  }

  public void setRealReturnPct(BigDecimal realReturnPct) {
    this.realReturnPct = realReturnPct;
  }

  public UUID getFundingStockItemId() {
    return fundingStockItemId;
  }

  public void setFundingStockItemId(UUID fundingStockItemId) {
    this.fundingStockItemId = fundingStockItemId;
  }

  public BigDecimal getReservedCash() {
    return reservedCash;
  }

  public void setReservedCash(BigDecimal reservedCash) {
    this.reservedCash = reservedCash;
  }

  public BigDecimal getStockDropPct() {
    return stockDropPct;
  }

  public void setStockDropPct(BigDecimal stockDropPct) {
    this.stockDropPct = stockDropPct;
  }

  public BigDecimal getBadOtherReturnPct() {
    return badOtherReturnPct;
  }

  public void setBadOtherReturnPct(BigDecimal badOtherReturnPct) {
    this.badOtherReturnPct = badOtherReturnPct;
  }

  public List<Event> getEvents() {
    return events;
  }

  public void setEvents(List<Event> events) {
    this.events = events;
  }

  /** 날짜가 정해진 큰돈 한 건. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Event {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate eventDate;

    private String name;

    private String kind;

    private BigDecimal amount;

    public LocalDate getEventDate() {
      return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
      this.eventDate = eventDate;
    }

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public String getKind() {
      return kind;
    }

    public void setKind(String kind) {
      this.kind = kind;
    }

    public BigDecimal getAmount() {
      return amount;
    }

    public void setAmount(BigDecimal amount) {
      this.amount = amount;
    }
  }
}

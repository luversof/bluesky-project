package net.luversof.api.stock.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 은퇴 계획 입력값. 사용자마다 한 줄이고, 날짜가 정해진 큰돈({@link RetirementPlanEvent})을 함께 갖는다.
 *
 * <p>개인 금액은 이 테이블에만 둔다(코드 · 기본값에 넣지 않는다). 금액은 모두 오늘 물가 기준이다.
 */
@Table("RetirementPlan")
public class RetirementPlan {

  @Id
  @Column("id")
  private UUID id;

  @Column("user_id")
  private UUID userId;

  @Column("birthDate")
  private LocalDate birthDate;

  @Column("retireMonth")
  private Integer retireMonth;

  @Column("untilAge")
  private Integer untilAge;

  @Column("annualSpending")
  private BigDecimal annualSpending;

  @Column("monthlySaving")
  private BigDecimal monthlySaving;

  @Column("severancePay")
  private BigDecimal severancePay;

  @Column("severanceYearlyIncrease")
  private BigDecimal severanceYearlyIncrease;

  @Column("pensionMonthly")
  private BigDecimal pensionMonthly;

  @Column("pensionStartAge")
  private Integer pensionStartAge;

  @Column("realReturnPct")
  private BigDecimal realReturnPct;

  @Column("fundingStockItem_id")
  private UUID fundingStockItemId;

  @Column("reservedCash")
  private BigDecimal reservedCash;

  @Column("stockDropPct")
  private BigDecimal stockDropPct;

  @Column("badOtherReturnPct")
  private BigDecimal badOtherReturnPct;

  /** 저장하면 통째로 지우고 다시 넣는다(Spring Data JDBC 집합). */
  @MappedCollection(idColumn = "retirementPlan_id", keyColumn = "displayOrder")
  private List<RetirementPlanEvent> events = new ArrayList<>();

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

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

  public List<RetirementPlanEvent> getEvents() {
    return events;
  }

  public void setEvents(List<RetirementPlanEvent> events) {
    this.events = events;
  }
}

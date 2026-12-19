package net.luversof.api.stock.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/** 은퇴 계획에서 날짜가 정해진 큰돈 한 건(납부금, 집 매도금 등). */
@Table("RetirementPlanEvent")
public record RetirementPlanEvent(
    @Column("eventDate") LocalDate eventDate,
    @Column("name") String name,
    @Column("kind") Kind kind,
    @Column("amount") BigDecimal amount) {

  public enum Kind {
    /** 지정 종목을 팔아 내는 돈. */
    STOCK_SALE,
    /** 그 밖의 자산에서 내는 돈. */
    OUT,
    /** 들어오는 돈. */
    IN
  }
}

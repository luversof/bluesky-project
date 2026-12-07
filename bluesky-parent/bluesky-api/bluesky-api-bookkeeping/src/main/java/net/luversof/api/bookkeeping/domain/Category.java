package net.luversof.api.bookkeeping.domain;

import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import net.luversof.api.bookkeeping.constant.CategoryKind;

/**
 * 분류. parentId 가 null 이면 대분류, 있으면 소분류(2단계 고정). statsExcluded 면 이 분류(대분류면 소분류까지)의 내역을 수입 · 지출 합계에서
 * 뺀다 - 투자 평가액 반영처럼 돈을 번 것이 아닌 내역. 잔액 · 순자산에는 그대로 들어간다.
 */
@Table("Category")
public record Category(
    @Id UUID id,
    @Column("book_id") UUID bookId,
    @Column("parent_id") UUID parentId,
    CategoryKind kind,
    String name,
    @Column("displayOrder") int displayOrder,
    boolean hidden,
    @Column("statsExcluded") boolean statsExcluded) {}

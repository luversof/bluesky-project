package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;

/** 통계에서 빼는 분류: 표시한 분류와 그 소분류의 내역은 내역 화면 합계에서도 빠진다(api 합계 쿼리와 같은 규칙). */
class BookkeepingStatsExcludedTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;

  @Test
  void flaggedCategoryAndItsChildrenAreLeftOutOfTotals() {
    var salary = category(null, false);
    var revalue = category(null, true);
    var child = category(revalue.id(), false);
    var categories = BookkeepingView.categoriesById(List.of(salary, revalue, child));
    assertThat(BookkeepingView.statsExcluded(categories))
        .containsExactlyInAnyOrder(revalue.id(), child.id());

    var kept = income(salary.id());
    var entries = List.of(kept, income(revalue.id()), income(child.id()));
    assertThat(BookkeepingView.countedInStats(entries, categories)).containsExactly(kept);
    // 표시한 분류가 없으면 받은 목록 그대로
    var plain = BookkeepingView.categoriesById(List.of(salary));
    assertThat(BookkeepingView.countedInStats(entries, plain)).isSameAs(entries);
  }

  static Category category(UUID parentId, boolean statsExcluded) {
    return new Category(
        UUID.randomUUID(), BOOK, parentId, CategoryKind.INCOME, "분류", 0, false, statsExcluded);
  }

  static Entry income(UUID categoryId) {
    return new Entry(
        UUID.randomUUID(),
        BOOK,
        EntryType.INCOME,
        LocalDate.of(2026, 1, 2),
        null,
        new BigDecimal("1000"),
        null,
        UUID.randomUUID(),
        null,
        categoryId,
        null,
        null,
        null,
        null,
        null);
  }
}

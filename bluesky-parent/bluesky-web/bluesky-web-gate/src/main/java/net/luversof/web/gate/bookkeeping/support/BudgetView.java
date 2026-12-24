package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient.Budget;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;

/** 예산 설정 칸 값. 예산 대비 지출은 통계 화면의 예산 열(StatsView.Budgets). */
public final class BudgetView {

  /** 최근 평균의 전체 지출 키(대분류는 id 문자열). */
  public static final String TOTAL = "total";

  private BudgetView() {}

  /** 설정 입력 칸 값(없으면 빈 칸). */
  public static String input(List<Budget> budgets, UUID categoryId) {
    return budgets.stream()
        .filter(b -> Objects.equals(b.categoryId(), categoryId))
        .findFirst()
        .map(b -> b.amount().stripTrailingZeros().toPlainString())
        .orElse("");
  }

  /**
   * 최근 평균에서 뺄 첫 달. 이번 달과 마지막 내역이 든 달 가운데 앞선 달이다 - 백업을 가끔 올리는 가계부는 지난달도 다 차지 않아, 온전한 달로 나누면 평균이 낮게
   * 나왔다.
   */
  public static java.time.YearMonth averageBefore(
      java.time.YearMonth current, java.time.LocalDate enteredUntil, int monthStartDay) {
    if (enteredUntil == null) {
      return current;
    }
    var last = Period.monthOf(enteredUntil, monthStartDay);
    return last.isBefore(current) ? last : current;
  }

  /**
   * 예산 칸 옆에 둘 최근 months 달 평균 지출: 키는 {@link #TOTAL}(전체) · 지출 대분류 id 문자열. 예산과 같이 기준통화 지출만 세고 소분류는
   * 대분류에 합친다. 내역이 없는 대분류는 키가 없다.
   */
  public static Map<String, BigDecimal> recentAverages(
      List<MonthCategoryTotal> totals,
      Map<UUID, Category> categoriesById,
      String baseCurrency,
      int months) {
    var sums = new HashMap<String, BigDecimal>();
    for (var t : totals) {
      if (t.kind() != CategoryKind.EXPENSE || !baseCurrency.equals(t.currency())) {
        continue;
      }
      sums.merge(TOTAL, t.amount(), BigDecimal::add);
      var c = t.categoryId() == null ? null : categoriesById.get(t.categoryId());
      if (c != null) {
        var top = c.parentId() == null ? c.id() : c.parentId();
        sums.merge(top.toString(), t.amount(), BigDecimal::add);
      }
    }
    var divisor = BigDecimal.valueOf(months);
    sums.replaceAll((k, v) -> v.divide(divisor, 2, RoundingMode.HALF_UP));
    return sums;
  }
}

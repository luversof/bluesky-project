package net.luversof.web.gate.bookkeeping.support;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient.Budget;

/** 예산 설정 칸 값. 예산 대비 지출은 통계 화면의 예산 열(StatsView.Budgets). */
public final class BudgetView {

  private BudgetView() {}

  /** 설정 입력 칸 값(없으면 빈 칸). */
  public static String input(List<Budget> budgets, UUID categoryId) {
    return budgets.stream()
        .filter(b -> Objects.equals(b.categoryId(), categoryId))
        .findFirst()
        .map(b -> b.amount().stripTrailingZeros().toPlainString())
        .orElse("");
  }
}

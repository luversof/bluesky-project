package net.luversof.web.gate.bookkeeping.support;

import java.time.DayOfWeek;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.i18n.LocaleContextHolder;

import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Recurring;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.RecurringCommand;

/** 반복 내역 표시: 주기 문구 · 제목 · 모달의 주기 선택지. */
public final class RecurringView {

  /** 모달에서 고르는 주기(날짜에서 일 · 요일 · 월을 딴다). */
  public static final List<String> CYCLES = List.of("MONTHLY", "WEEKLY", "YEARLY");

  private RecurringView() {}

  /** "매월 31일" · "매주 월요일" · "매년 2월 29일"(그 달에 없으면 말일). */
  public static String cycleLabel(Recurring r) {
    return switch (r.cycle()) {
      case "WEEKLY" ->
          BookkeepingView.msg("bookkeeping.recurring.cycle.WEEKLY", weekday(r.dayOfWeek()));
      case "YEARLY" ->
          BookkeepingView.msg(
              "bookkeeping.recurring.cycle.YEARLY", r.monthOfYear(), r.dayOfMonth());
      default -> BookkeepingView.msg("bookkeeping.recurring.cycle.MONTHLY", r.dayOfMonth());
    };
  }

  /** 이체는 "보낸 자산 → 받은 자산", 나머지는 분류. 내용이 있으면 뒤에 붙인다. */
  public static String title(
      Recurring r, Map<UUID, AssetBalance> assets, Map<UUID, Category> categories) {
    var head = head(r.type(), r.assetId(), r.toAssetId(), r.categoryId(), assets, categories);
    return r.content() == null ? head : head + " · " + r.content();
  }

  /** 반복으로 만들 만한 내역의 제목. */
  public static String title(
      Entry e, Map<UUID, AssetBalance> assets, Map<UUID, Category> categories) {
    return head(e.type(), e.assetId(), e.toAssetId(), e.categoryId(), assets, categories)
        + " · "
        + e.content().strip();
  }

  private static String head(
      EntryType type,
      UUID assetId,
      UUID toAssetId,
      UUID categoryId,
      Map<UUID, AssetBalance> assets,
      Map<UUID, Category> categories) {
    return type == EntryType.TRANSFER
        ? BookkeepingView.assetName(assets, assetId)
            + " → "
            + BookkeepingView.assetName(assets, toAssetId)
        : BookkeepingView.categoryPath(categories, categoryId);
  }

  /** 매달 나온다고 보는 데 필요한 지난 달 수. */
  public static final int SUGGEST_MONTHS = 3;

  /** 달마다 날짜가 이만큼까지 달라도 같은 날로 본다(주말이면 밀리는 자동이체). */
  private static final int SUGGEST_DAY_SPREAD = 5;

  /**
   * 반복으로 만들 만한 내역: 끝난 지난 석 달(달력 월)에 같은 내용이 달마다 한 번씩, 비슷한 날에 나왔고 반복에 없는 것. 가장 최근 내역으로 준다(날짜 순).
   *
   * @param entries 석 달 전 1일부터 오늘까지
   */
  public static List<Entry> suggestions(
      List<Entry> entries, List<Recurring> recurrings, YearMonth thisMonth) {
    var known =
        recurrings.stream()
            .filter(r -> r.content() != null)
            .map(r -> r.type() + "|" + r.content().strip())
            .collect(Collectors.toSet());
    return entries.stream()
        .filter(e -> e.content() != null && !e.content().isBlank())
        .collect(Collectors.groupingBy(e -> e.type() + "|" + e.content().strip()))
        .entrySet()
        .stream()
        .filter(g -> !known.contains(g.getKey()) && monthly(g.getValue(), thisMonth))
        .map(g -> g.getValue().stream().max(Comparator.comparing(Entry::entryDate)).orElseThrow())
        .sorted(
            Comparator.comparing((Entry e) -> e.entryDate().getDayOfMonth())
                .thenComparing(Entry::content))
        .toList();
  }

  /** 반복 후보를 그대로 매월 반복으로: 금액은 마지막 내역, 시작은 그다음 달 같은 날(이미 넣은 회차가 예정에 다시 나오지 않게). */
  public static RecurringCommand monthlyFrom(Entry e) {
    var start = e.entryDate().plusMonths(1);
    return new RecurringCommand(
        e.type(),
        e.amount(),
        e.toAmount(),
        e.assetId(),
        e.toAssetId(),
        e.categoryId(),
        e.content(),
        e.memo(),
        "MONTHLY",
        e.entryDate().getDayOfMonth(),
        null,
        null,
        start,
        null);
  }

  private static boolean monthly(List<Entry> same, YearMonth thisMonth) {
    var past =
        same.stream().filter(e -> YearMonth.from(e.entryDate()).isBefore(thisMonth)).toList();
    var months = past.stream().map(e -> YearMonth.from(e.entryDate())).distinct().count();
    var days = past.stream().mapToInt(e -> e.entryDate().getDayOfMonth()).summaryStatistics();
    return past.size() == SUGGEST_MONTHS
        && months == SUGGEST_MONTHS
        && days.getMax() - days.getMin() <= SUGGEST_DAY_SPREAD;
  }

  private static String weekday(int dayOfWeek) {
    return DayOfWeek.of(dayOfWeek).getDisplayName(TextStyle.FULL, LocaleContextHolder.getLocale());
  }
}

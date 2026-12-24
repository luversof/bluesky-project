package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.util.UriComponentsBuilder;

import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.DailyTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthRange;
import net.luversof.web.gate.stock.support.StockViewSupport;

/** 가계부 화면 표시 도우미: 금액 · 월 · 달력 · 통화별 합계. 모든 문구는 메시지 키(bookkeepingUiMessage). */
public final class BookkeepingView {

  /** 가계부 · 자산을 만들 때 고르는 통화. 그 밖의 ISO 코드는 API 가 받지만 화면에는 이것만 둔다. */
  public static final List<String> CURRENCIES = List.of("KRW", "USD", "JPY", "EUR", "CNY", "GBP");

  private BookkeepingView() {}

  public static String msg(String code, Object... args) {
    return StockViewSupport.msg(code, args);
  }

  /** 통화 소수 자릿수에 맞춘 금액(천 단위 구분). */
  public static String amount(BigDecimal value, String currency) {
    var format = NumberFormat.getNumberInstance(LocaleContextHolder.getLocale());
    int digits = fractionDigits(currency);
    format.setMinimumFractionDigits(digits);
    format.setMaximumFractionDigits(digits);
    return format.format(value == null ? BigDecimal.ZERO : value);
  }

  /** 금액에, 기준통화가 아니면 통화 코드를 붙인다("5.00 USD") - 통화가 섞인 목록에서 자릿수만으로는 구별이 안 된다. */
  public static String amount(BigDecimal value, String currency, String base) {
    var text = amount(value, currency);
    return currency == null || currency.equals(base) ? text : text + " " + currency;
  }

  /**
   * 좁은 칸(모바일 달력, 칸 폭 약 40px)용 짧은 금액: 222만 · 1억(영어는 2M). 100 미만은 소수 둘째 자리까지(0.01 USD 가 "0" 이 됐다).
   */
  public static String shortAmount(BigDecimal value) {
    if (value != null && value.abs().compareTo(BigDecimal.valueOf(100)) < 0) {
      return plainAmount(value.setScale(2, java.math.RoundingMode.HALF_UP));
    }
    var format =
        NumberFormat.getCompactNumberInstance(
            LocaleContextHolder.getLocale(), NumberFormat.Style.SHORT);
    format.setMaximumFractionDigits(0);
    // BigDecimal 을 넘기면 JDK 가 소수 자리 설정을 무시해 "222만" · "1억" 이 된다 - 화면 표시용이라 double 로 충분하다
    var text = format.format(value == null ? 0 : value.doubleValue());
    // 단위를 고른 뒤 반올림해 9,800 이 "10천" 이 된다 - 적힌 값을 다시 읽어 한 번 더 적으면 "1만" 이 된다
    var rounded = format.parse(text, new ParsePosition(0));
    return rounded == null ? text : format.format(rounded.doubleValue());
  }

  /** 입력 칸에 넣을 금액(구분 기호 없음, 뒤 0 제거). */
  public static String plainAmount(BigDecimal value) {
    return value == null ? "" : value.stripTrailingZeros().toPlainString();
  }

  static int fractionDigits(String currency) {
    try {
      int digits = Currency.getInstance(currency).getDefaultFractionDigits();
      return digits < 0 ? 2 : Math.min(digits, 4);
    } catch (IllegalArgumentException | NullPointerException e) {
      return 2;
    }
  }

  /** "2026-11" → YearMonth. 형식이 틀리면 null(오늘이 속한 월). */
  /** 주소로 들어온 해. 날짜 계산이나 DB 가 못 받는 값은 없는 것으로 본다. */
  public static boolean validYear(Integer year) {
    return year != null && year >= 1900 && year <= 2999;
  }

  public static YearMonth parseMonth(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      var month = YearMonth.parse(value.strip());
      return validYear(month.getYear()) ? month : null;
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  /** "yyyy-MM-dd" → LocalDate. 형식이 틀리면 null. */
  public static LocalDate parseDate(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(value.strip());
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  /** 월 이름(메시지 키 bookkeeping.month.pattern 의 형식, 예: 2026년 11월). */
  public static String monthLabel(YearMonth month) {
    return month.format(
        DateTimeFormatter.ofPattern(
            msg("bookkeeping.month.pattern"), LocaleContextHolder.getLocale()));
  }

  /** 기간 표시(예: 10.25 ~ 11.24). */
  public static String rangeLabel(MonthRange range) {
    var f = DateTimeFormatter.ofPattern("M.d");
    return range.from().format(f) + " ~ " + range.to().format(f);
  }

  /**
   * 달력 칸의 날짜 글자. 월 시작일이 1일이 아니면 한 판이 두 달에 걸치므로 첫 칸과 1일 칸에는 달을 붙인다(11.25 · 12.1) - 그냥 "1" 이면 달이 바뀌는
   * 자리가 드러나지 않았다(2026-12-08).
   */
  public static String calendarDay(LocalDate date, MonthRange range) {
    boolean spans = range.from().getDayOfMonth() != 1;
    if (spans && (date.getDayOfMonth() == 1 || date.equals(range.from()))) {
      return date.format(DateTimeFormatter.ofPattern("M.d"));
    }
    return String.valueOf(date.getDayOfMonth());
  }

  /** 여러 달 기간 표시 - 해를 넘을 수 있어 연도까지(예: 2025.12.25 ~ 2026.12.24). */
  public static String spanLabel(MonthRange range) {
    var f = DateTimeFormatter.ofPattern("yyyy.M.d");
    return range.from().format(f) + " ~ " + range.to().format(f);
  }

  public static String dayLabel(LocalDate date) {
    return date.format(
        DateTimeFormatter.ofPattern(
            msg("bookkeeping.day.pattern"), LocaleContextHolder.getLocale()));
  }

  /** 날짜 머리 - withYear 면 연도까지(검색 결과는 여러 해에 걸친다). */
  public static String dayLabel(LocalDate date, boolean withYear) {
    return withYear
        ? date.format(
            DateTimeFormatter.ofPattern(
                msg("bookkeeping.day.patternYear"), LocaleContextHolder.getLocale()))
        : dayLabel(date);
  }

  /** 달력 한 칸. date 가 null 이면 기간 밖 빈칸. */
  public record CalendarDay(LocalDate date, boolean today, List<DailyTotal> totals) {}

  /** 일요일부터 시작하는 주 단위 칸. 기간(월 시작일 기준) 밖은 빈칸. */
  public static List<List<CalendarDay>> calendar(MonthRange range, List<DailyTotal> daily) {
    Map<LocalDate, List<DailyTotal>> byDate =
        daily.stream().collect(Collectors.groupingBy(DailyTotal::date));
    var today = LocalDate.now();
    var weeks = new ArrayList<List<CalendarDay>>();
    var week = new ArrayList<CalendarDay>();
    int lead = range.from().getDayOfWeek().getValue() % 7; // 일요일 = 0
    for (int i = 0; i < lead; i++) {
      week.add(new CalendarDay(null, false, List.of()));
    }
    for (var d = range.from(); !d.isAfter(range.to()); d = d.plusDays(1)) {
      week.add(new CalendarDay(d, d.equals(today), byDate.getOrDefault(d, List.of())));
      if (d.getDayOfWeek() == DayOfWeek.SATURDAY) {
        weeks.add(week);
        week = new ArrayList<>();
      }
    }
    if (!week.isEmpty()) {
      while (week.size() < 7) {
        week.add(new CalendarDay(null, false, List.of()));
      }
      weeks.add(week);
    }
    return weeks;
  }

  /** 통화별 수입 · 지출 합. */
  public record CurrencyTotal(String currency, BigDecimal income, BigDecimal expense) {
    public BigDecimal net() {
      return income.subtract(expense);
    }
  }

  /** 일별 합을 통화별로 더한다(통화 이름 순). */
  public static List<CurrencyTotal> totals(List<DailyTotal> daily) {
    var sums = new java.util.TreeMap<String, BigDecimal[]>();
    for (var d : daily) {
      var s =
          sums.computeIfAbsent(
              d.currency(), k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      s[0] = s[0].add(d.income());
      s[1] = s[1].add(d.expense());
    }
    var result = new ArrayList<CurrencyTotal>();
    sums.forEach((currency, s) -> result.add(new CurrencyTotal(currency, s[0], s[1])));
    return result;
  }

  /** 자산 id → 자산(숨긴 자산 포함, 목록 순서 유지). */
  public static Map<UUID, AssetBalance> assetsById(List<AssetBalance> assets) {
    var map = new LinkedHashMap<UUID, AssetBalance>();
    assets.forEach(a -> map.put(a.asset().id(), a));
    return map;
  }

  /** 분류 id → 분류. */
  public static Map<UUID, Category> categoriesById(List<Category> categories) {
    var map = new LinkedHashMap<UUID, Category>();
    categories.forEach(c -> map.put(c.id(), c));
    return map;
  }

  /** "대분류 > 소분류" 또는 "대분류". 없으면 빈 문자열. */
  public static String categoryPath(Map<UUID, Category> byId, UUID categoryId) {
    var c = categoryId == null ? null : byId.get(categoryId);
    if (c == null) {
      return "";
    }
    var parent = c.parentId() == null ? null : byId.get(c.parentId());
    return parent == null ? c.name() : parent.name() + " > " + c.name();
  }

  /** 통계에서 빼는 분류 id: 표시한 분류와 표시한 대분류의 소분류. 이 분류의 내역은 수입 · 지출 합계에 넣지 않는다. */
  public static java.util.Set<UUID> statsExcluded(Map<UUID, Category> categories) {
    return categories.values().stream()
        .filter(c ->
            c.statsExcluded()
                || (c.parentId() != null
                    && categories.containsKey(c.parentId())
                    && categories.get(c.parentId()).statsExcluded()))
        .map(Category::id)
        .collect(Collectors.toSet());
  }

  /** 수입 · 지출 합계에 넣는 내역만(통계에서 빼는 분류의 내역을 거른다). */
  public static List<Entry> countedInStats(List<Entry> entries, Map<UUID, Category> categories) {
    var excluded = statsExcluded(categories);
    return excluded.isEmpty()
        ? entries
        : entries.stream().filter(e -> !excluded.contains(e.categoryId())).toList();
  }

  /** 내역 한 줄 제목: 이체는 "보낸 자산 → 받은 자산", 나머지는 분류. */
  public static String entryTitle(
      Entry entry, Map<UUID, AssetBalance> assets, Map<UUID, Category> categories) {
    if (entry.type() == EntryType.TRANSFER) {
      return assetName(assets, entry.assetId()) + " → " + assetName(assets, entry.toAssetId());
    }
    return categoryPath(categories, entry.categoryId());
  }

  /**
   * 내역 한 줄의 보조글: "내용 · 자산 · 할부". 이체는 제목에 자산이 이미 있어 자산을 빼고, 제목과 같은 내용(편한가계부에서 가져온 이체는 내용이 "보낸 → 받은"
   * 이다)도 뺀다. 남는 게 없으면 빈 문자열.
   */
  public static String entrySub(
      Entry entry, Map<UUID, AssetBalance> assets, Map<UUID, Category> categories) {
    var parts = new ArrayList<String>();
    var content = entry.content() == null ? "" : entry.content().strip();
    if (!content.isEmpty() && !content.equals(entryTitle(entry, assets, categories))) {
      parts.add(content);
    }
    if (entry.type() != EntryType.TRANSFER) {
      parts.add(assetName(assets, entry.assetId()));
    }
    if (entry.installmentMonths() != null) {
      parts.add(msg("bookkeeping.field.installment.months", entry.installmentMonths()));
    }
    parts.removeIf(String::isEmpty);
    return String.join(" · ", parts);
  }

  /** 화면이 따옴표를 둘러 보여 줄 검색어. 내용이 똑같은 것만 찾는 "김밥" 은 이미 두른 따옴표를 벗긴다. */
  public static String searchWord(String q) {
    return q != null && q.length() > 2 && q.startsWith("\"") && q.endsWith("\"")
        ? q.substring(1, q.length() - 1)
        : q;
  }

  /** 메모 발췌에서 찾은 말 앞에 남기는 글자 수. */
  private static final int MEMO_LEAD = 15;

  /** 검색어가 메모에 있으면 그 둘레를 한 줄로(왜 걸렸는지 보이게). 없으면 빈 문자열. 줄 끝은 화면이 자른다. */
  public static String memoHit(String memo, String q) {
    if (memo == null || q == null || q.isBlank()) {
      return "";
    }
    var line = memo.strip().replaceAll("\\s+", " ");
    var at = line.toLowerCase().indexOf(q.strip().replaceAll("\\s+", " ").toLowerCase());
    if (at < 0) {
      return "";
    }
    return at <= MEMO_LEAD ? line : "…" + line.substring(at - MEMO_LEAD);
  }

  public static String assetName(Map<UUID, AssetBalance> assets, UUID assetId) {
    var a = assetId == null ? null : assets.get(assetId);
    return a == null ? "" : a.asset().name();
  }

  public static String assetCurrency(Map<UUID, AssetBalance> assets, UUID assetId) {
    var a = assetId == null ? null : assets.get(assetId);
    return a == null ? "" : a.asset().currency();
  }

  /** 선택지 한 줄. child 면 소분류(들여 보여 준다). */
  public record Option(UUID id, String label, boolean child) {}

  /** 이 종류의 분류: 대분류 다음에 그 소분류. 숨긴 분류는 빼되 keep(지금 고른 값)과 그 대분류는 남긴다. */
  public static List<Option> categoryOptions(
      List<Category> all, CategoryKind kind, Collection<UUID> keep) {
    var result = new ArrayList<Option>();
    for (var parent : all) {
      if (parent.parentId() != null
          || parent.kind() != kind
          || !(visible(parent.hidden(), parent.id(), keep)
              || all.stream()
                  .anyMatch(c -> parent.id().equals(c.parentId()) && keep.contains(c.id())))) {
        continue;
      }
      result.add(new Option(parent.id(), parent.name(), false));
      for (var child : all) {
        if (parent.id().equals(child.parentId()) && visible(child.hidden(), child.id(), keep)) {
          result.add(new Option(child.id(), child.name(), true));
        }
      }
    }
    return result;
  }

  /**
   * 자산 선택지. 숨긴 자산은 빼되 keep 은 남긴다. 통화는 기준통화(base)가 아닐 때만 이름 뒤에 붙인다 - 금액과 같은 규칙(모두 기준통화면 줄마다 "(KRW)"
   * 가 붙어 군더더기였다, 2026-12-08). base 가 null 이면 늘 붙인다.
   */
  public static List<Option> assetOptions(
      List<AssetBalance> all, Collection<UUID> keep, String base) {
    return all.stream()
        .map(AssetBalance::asset)
        .filter(a -> visible(a.hidden(), a.id(), keep))
        .map(a ->
            new Option(
                a.id(),
                a.currency().equals(base) ? a.name() : a.name() + " (" + a.currency() + ")",
                false))
        .toList();
  }

  /** 새 이체의 받는 자산 처음 값: 보내는 자산(null 이면 목록의 첫 자산)이 아닌 첫 자산, 같은 통화 먼저. 없으면 null. */
  public static UUID otherAsset(List<AssetBalance> all, UUID from) {
    var shown = all.stream().map(AssetBalance::asset).filter(a -> !a.hidden()).toList();
    var source = all.stream().map(AssetBalance::asset).filter(a -> a.id().equals(from)).findFirst();
    var sender = source.orElse(shown.isEmpty() ? null : shown.get(0));
    return shown.stream()
        .filter(a -> !a.id().equals(sender.id()))
        .min(java.util.Comparator.comparing(a -> !a.currency().equals(sender.currency())))
        .map(a -> a.id())
        .orElse(null);
  }

  private static boolean visible(boolean hidden, UUID id, Collection<UUID> keep) {
    return !hidden || keep.contains(id);
  }

  /**
   * 월 화면 주소. pairs 는 이름 · 값 순서이고 값이 null 이거나 빈 것은 뺀다.
   *
   * @param month null 이면 넣지 않는다(오늘이 속한 월)
   */
  public static String href(UUID bookId, YearMonth month, String... pairs) {
    var builder = UriComponentsBuilder.fromPath("/bookkeeping/" + bookId);
    if (month != null) {
      builder.queryParam("month", month.toString());
    }
    for (int i = 0; i + 1 < pairs.length; i += 2) {
      if (pairs[i + 1] != null && !pairs[i + 1].isEmpty()) {
        builder.queryParam(pairs[i], pairs[i + 1]);
      }
    }
    return builder.encode().toUriString();
  }

  public static String str(Object value) {
    return value == null ? null : value.toString();
  }
}

package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.CategoryTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.DailyTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.LargeExpense;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthContentTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthRange;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthTotal;

/**
 * 통계 화면 집계: 분류별 비중(대분류로 묶기 · 한 대분류 펼치기)과 월별 추이. 한 통화씩 본다(환산 없음).
 *
 * <p>API 의 분류별 합은 내역이 가리킨 분류 그대로라, 소분류 합을 부모로 올려 대분류 비중을 만든다.
 */
public final class StatsView {

  private StatsView() {}

  /**
   * 한 조각. drillParentId 가 있으면 그 대분류를 펼쳐 볼 수 있다. ownOfParent 면 "대분류에 직접 쓴 것".
   *
   * @param percent 소수 첫째 자리까지
   */
  public record Slice(
      UUID categoryId,
      String name,
      BigDecimal amount,
      BigDecimal percent,
      UUID drillParentId,
      boolean ownOfParent) {

    public String percentText() {
      return StatsView.percentText(amount, percent);
    }
  }

  /** "45.9%". 금액이 있는데 0.0 으로 반올림되면 "<0.1%". */
  static String percentText(BigDecimal amount, BigDecimal percent) {
    return amount.signum() != 0 && percent.signum() == 0 ? "<0.1%" : percent.toPlainString() + "%";
  }

  /** 통화 선택지 "기준통화 환산"의 값. */
  public static final String CONVERTED = "FX";

  /**
   * 분류별 합을 기준통화로. 환율이 없는 통화는 빼고 missing 에 "USD 2026-11" 꼴로 남긴다.
   *
   * @param rates 그 달 환율(외화 1 = 기준통화 rate)
   */
  public static List<CategoryTotal> convert(
      List<CategoryTotal> totals,
      String base,
      YearMonth month,
      Map<String, BigDecimal> rates,
      Set<String> missing) {
    var result = new ArrayList<CategoryTotal>();
    for (var t : totals) {
      var amount = FxView.toBase(t.amount(), t.currency(), base, rates);
      if (amount == null) {
        missing.add(t.currency() + " " + month);
      } else {
        result.add(new CategoryTotal(t.categoryId(), t.kind(), base, amount));
      }
    }
    return result;
  }

  /** 월별 합을 달마다 그 달 환율로 기준통화 한 줄로 합친다. 환율이 없는 통화 · 달은 빼고 missing 에. */
  public static List<MonthTotal> convertTrend(
      List<MonthTotal> trend,
      String base,
      Map<YearMonth, Map<String, BigDecimal>> rates,
      Set<String> missing) {
    var sums = new TreeMap<YearMonth, BigDecimal[]>();
    for (var t : trend) {
      var sum =
          sums.computeIfAbsent(t.month(), m -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      var monthRates = rates.getOrDefault(t.month(), Map.of());
      var income = FxView.toBase(t.income(), t.currency(), base, monthRates);
      var expense = FxView.toBase(t.expense(), t.currency(), base, monthRates);
      if (income == null) {
        if (t.income().signum() != 0 || t.expense().signum() != 0) {
          missing.add(t.currency() + " " + t.month());
        }
        continue;
      }
      sum[0] = sum[0].add(income);
      sum[1] = sum[1].add(expense);
    }
    var result = new ArrayList<MonthTotal>();
    sums.forEach((m, s) -> result.add(new MonthTotal(m, base, s[0], s[1])));
    return result;
  }

  /** 통계 표의 예산 열: 대분류별 · 전체. 지출 · 대분류 단계 · 기준통화일 때만 화면이 싣는다. */
  public record Budgets(Map<UUID, BigDecimal> byCategory, BigDecimal total) {

    public static Budgets of(List<BudgetClient.Budget> budgets) {
      var byCategory = new LinkedHashMap<UUID, BigDecimal>();
      BigDecimal total = null;
      for (var b : budgets) {
        if (b.categoryId() == null) {
          total = b.amount();
        } else {
          byCategory.put(b.categoryId(), b.amount());
        }
      }
      return new Budgets(byCategory, total);
    }

    public BigDecimal of(UUID categoryId) {
      return byCategory.get(categoryId);
    }

    /** 월 예산을 months 달치로(통계 월별은 한 해 합과 견준다). */
    public Budgets times(int months) {
      var m = BigDecimal.valueOf(months);
      var scaled = new LinkedHashMap<UUID, BigDecimal>();
      byCategory.forEach((k, v) -> scaled.put(k, v.multiply(m)));
      return new Budgets(scaled, total == null ? null : total.multiply(m));
    }
  }

  /** 분류별 합에 나온 통화(이름 순). */
  public static List<String> currencies(List<CategoryTotal> totals, List<MonthTotal> trend) {
    var set = new TreeSet<String>();
    totals.forEach(t -> set.add(t.currency()));
    trend.forEach(t -> set.add(t.currency()));
    return new ArrayList<>(set);
  }

  /** 고른 통화가 있으면 그것, 없으면 기준통화(있으면) 또는 첫 통화. 하나도 없으면 기준통화. */
  public static String pickCurrency(
      String requested, List<String> currencies, String baseCurrency) {
    if (requested != null && currencies.contains(requested)) {
      return requested;
    }
    if (currencies.contains(baseCurrency) || currencies.isEmpty()) {
      return baseCurrency;
    }
    return currencies.get(0);
  }

  /**
   * 조각 목록(큰 것 먼저). parent 가 null 이면 대분류별, 있으면 그 대분류의 소분류별(+ 대분류에 직접 쓴 몫).
   *
   * @param categories 가계부의 모든 분류(숨긴 것 포함 - 지난 내역이 가리킬 수 있다)
   */
  public static List<Slice> slices(
      List<CategoryTotal> totals,
      List<Category> categories,
      String currency,
      CategoryKind kind,
      UUID parent) {
    Map<UUID, Category> byId = new LinkedHashMap<>();
    categories.forEach(c -> byId.put(c.id(), c));
    var sums = new LinkedHashMap<UUID, BigDecimal>();
    for (var t : totals) {
      if (!t.currency().equals(currency) || t.kind() != kind) {
        continue;
      }
      var c = byId.get(t.categoryId());
      var root = c == null || c.parentId() == null ? t.categoryId() : c.parentId();
      if (parent == null) {
        sums.merge(root, t.amount(), BigDecimal::add);
      } else if (parent.equals(root)) {
        sums.merge(t.categoryId(), t.amount(), BigDecimal::add);
      }
    }
    var total = sums.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    var result = new ArrayList<Slice>();
    sums.forEach((id, amount) -> {
      var c = byId.get(id);
      boolean own = parent != null && parent.equals(id);
      // 표와 차트 범례가 같은 이름을 쓰도록 여기서 정한다
      var name =
          c == null
              ? "?"
              : own ? BookkeepingView.msg("bookkeeping.stats.parentOwn", c.name()) : c.name();
      var hasChildren = categories.stream().anyMatch(o -> id.equals(o.parentId()));
      result.add(
          new Slice(
              id,
              name,
              amount,
              percent(amount, total),
              parent == null && hasChildren ? id : null,
              own));
    });
    result.sort(Comparator.comparing(Slice::amount).reversed());
    return result;
  }

  public static BigDecimal sum(List<Slice> slices) {
    return slices.stream().map(Slice::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /** 이 통화의 월별 합. */
  public static List<MonthTotal> trend(List<MonthTotal> all, String currency) {
    return all.stream().filter(t -> t.currency().equals(currency)).toList();
  }

  // ---- 기간 통계(통계 화면 기간 Period)

  /** 현금흐름 표 한 줄. cumulative 는 기간 처음부터 이 칸까지 순수입 합. */
  public record FlowRow(
      String label, BigDecimal income, BigDecimal expense, BigDecimal net, BigDecimal cumulative) {

    /** 저축률(순수입 / 수입, %). 수입이 없으면 null. */
    public BigDecimal savingsRate() {
      return income.signum() <= 0 ? null : percent(net, income);
    }
  }

  /** 다 찬 칸들의 평균. count 는 나눈 칸 수. */
  public record FlowAverage(int count, BigDecimal income, BigDecimal expense, BigDecimal net) {}

  /**
   * 칸(달 · 해)마다의 평균. 아직 채우는 칸과, 내역이 시작되기 전의 빈 칸은 빼고 나눈다. 다 찬 칸이 둘이 안 되면 null.
   *
   * @param open 아직 다 차지 않은 첫 칸의 이름({@link Period#bucket})
   */
  public static FlowAverage average(List<FlowRow> rows, String open) {
    var full =
        rows.stream()
            .filter(r -> r.label().compareTo(open) < 0)
            .dropWhile(r -> r.income().signum() == 0 && r.expense().signum() == 0)
            .toList();
    if (full.size() < 2) {
      return null;
    }
    var count = BigDecimal.valueOf(full.size());
    var income = full.stream().map(FlowRow::income).reduce(BigDecimal.ZERO, BigDecimal::add);
    var expense = full.stream().map(FlowRow::expense).reduce(BigDecimal.ZERO, BigDecimal::add);
    var scale = Math.max(income.scale(), expense.scale());
    return new FlowAverage(
        full.size(),
        income.divide(count, scale, RoundingMode.HALF_UP),
        expense.divide(count, scale, RoundingMode.HALF_UP),
        income.subtract(expense).divide(count, scale, RoundingMode.HALF_UP));
  }

  /** 한 통화 월별 합을 기간 단위 칸으로. 내역 없는 칸도 0 으로 남긴다. 기간 밖 달은 버린다. */
  public static List<FlowRow> flowRows(List<MonthTotal> monthly, Period period) {
    var sums = new LinkedHashMap<String, BigDecimal[]>();
    period.buckets().forEach(b -> sums.put(b, new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO}));
    for (var t : monthly) {
      if (period.contains(t.month())) {
        var sum = sums.get(period.bucket(t.month()));
        sum[0] = sum[0].add(t.income());
        sum[1] = sum[1].add(t.expense());
      }
    }
    var result = new ArrayList<FlowRow>();
    var cumulative = BigDecimal.ZERO;
    for (var e : sums.entrySet()) {
      var net = e.getValue()[0].subtract(e.getValue()[1]);
      cumulative = cumulative.add(net);
      result.add(new FlowRow(e.getKey(), e.getValue()[0], e.getValue()[1], net, cumulative));
    }
    return result;
  }

  /** 월 · 분류별 합을 월 · 통화별 수입 · 지출로(분석 화면은 분류별 한 번 받은 것으로 추이까지 그린다). */
  public static List<MonthTotal> monthTotals(List<MonthCategoryTotal> rows) {
    var sums = new java.util.TreeMap<String, MonthTotal>();
    for (var t : rows) {
      boolean income = t.kind() == CategoryKind.INCOME;
      sums.merge(
          t.month() + "|" + t.currency(),
          new MonthTotal(
              t.month(),
              t.currency(),
              income ? t.amount() : BigDecimal.ZERO,
              income ? BigDecimal.ZERO : t.amount()),
          (a, b) ->
              new MonthTotal(
                  a.month(),
                  a.currency(),
                  a.income().add(b.income()),
                  a.expense().add(b.expense())));
    }
    return List.copyOf(sums.values());
  }

  /** 칸들의 합(label 은 표 바닥 줄 이름). */
  public static FlowRow flowTotal(List<FlowRow> rows, String label) {
    var income = rows.stream().map(FlowRow::income).reduce(BigDecimal.ZERO, BigDecimal::add);
    var expense = rows.stream().map(FlowRow::expense).reduce(BigDecimal.ZERO, BigDecimal::add);
    var net = income.subtract(expense);
    return new FlowRow(label, income, expense, net, net);
  }

  /** 월 · 분류 합을 달마다 그 달 환율로 기준통화로. 환율이 없는 통화 · 달은 빼고 missing 에. */
  public static List<MonthCategoryTotal> convertMonthly(
      List<MonthCategoryTotal> monthly,
      String base,
      Map<YearMonth, Map<String, BigDecimal>> rates,
      Set<String> missing) {
    var result = new ArrayList<MonthCategoryTotal>();
    for (var t : monthly) {
      var amount =
          FxView.toBase(t.amount(), t.currency(), base, rates.getOrDefault(t.month(), Map.of()));
      if (amount == null) {
        missing.add(t.currency() + " " + t.month());
      } else {
        result.add(new MonthCategoryTotal(t.month(), t.categoryId(), t.kind(), base, amount));
      }
    }
    return result;
  }

  /**
   * 내용(가게) 한 줄. name 이 null 이면 내용을 적지 않은 내역.
   *
   * @param before 견주는 기간의 금액, 견줄 것이 없으면 null
   */
  public record ContentSlice(
      String name, int count, BigDecimal amount, BigDecimal percent, BigDecimal before) {

    /** 증감률(%), 견줄 것이 없으면 null. */
    public BigDecimal change() {
      return StatsView.change(amount, before);
    }

    public String percentText() {
      return StatsView.percentText(amount, percent);
    }
  }

  /**
   * 내용(가게)별 지출 한 벌.
   *
   * @param top 많이 쓴 순
   * @param others top 에 들지 못한 내용의 수(0 이면 other 는 null)
   * @param other 그 합. 견주는 금액도 같은 내용끼리의 합이다
   * @param gone 견주는 기간에만 있는 내용의 수. 표에 한 줄로 넣어야 줄마다의 증감이 합계와 맞는다
   * @param goneTotal 그 내용들의 견주는 기간 금액
   */
  public record ContentView(
      List<ContentSlice> top,
      int others,
      ContentSlice other,
      ContentSlice total,
      int gone,
      BigDecimal goneTotal) {}

  /**
   * 기간 안 달의 지출을 내용끼리 더한다. 행의 통화는 하나여야 한다(고른 통화 또는 환산).
   *
   * @param prior 견주는 기간, 없으면 null
   */
  public static ContentView contents(
      List<MonthContentTotal> rows, Period period, Period prior, int limit) {
    var amounts = contentAmounts(rows, period);
    var before = prior == null ? Map.<String, BigDecimal>of() : contentAmounts(rows, prior);
    var counts = new java.util.HashMap<String, Integer>();
    for (var t : rows) {
      if (period.contains(t.month())) {
        counts.merge(t.content(), t.count(), Integer::sum);
      }
    }
    var total = amounts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    var all =
        amounts.entrySet().stream()
            .map(e ->
                new ContentSlice(
                    e.getKey(),
                    counts.get(e.getKey()),
                    e.getValue(),
                    percent(e.getValue(), total),
                    prior == null ? null : before.get(e.getKey())))
            .sorted(
                java.util.Comparator.comparing(ContentSlice::amount)
                    .reversed()
                    .thenComparing(s -> s.name() == null ? "" : s.name()))
            .toList();
    var rest = all.subList(Math.min(limit, all.size()), all.size());
    var beforeTotal = before.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    var gone = new java.util.HashMap<>(before);
    gone.keySet().removeAll(amounts.keySet());
    return new ContentView(
        all.subList(0, all.size() - rest.size()),
        rest.size(),
        rest.isEmpty() ? null : contentSum(rest, total, beforeSum(rest)),
        contentSum(all, total, beforeTotal),
        gone.size(),
        gone.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
  }

  private static BigDecimal beforeSum(List<ContentSlice> slices) {
    return slices.stream()
        .map(ContentSlice::before)
        .filter(java.util.Objects::nonNull)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static Map<String, BigDecimal> contentAmounts(
      List<MonthContentTotal> rows, Period period) {
    var amounts = new java.util.HashMap<String, BigDecimal>();
    for (var t : rows) {
      if (period.contains(t.month())) {
        amounts.merge(t.content(), t.amount(), BigDecimal::add);
      }
    }
    return amounts;
  }

  private static ContentSlice contentSum(
      List<ContentSlice> slices, BigDecimal total, BigDecimal before) {
    var amount = slices.stream().map(ContentSlice::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    return new ContentSlice(
        null,
        slices.stream().mapToInt(ContentSlice::count).sum(),
        amount,
        percent(amount, total),
        before);
  }

  /**
   * 내용별 지출을 달마다 그 달 환율로 기준통화로. 환율이 없는 통화 · 달은 뺀다(배지는 분류별이 이미 낸다).
   *
   * <p>가게마다 따로 반올림하면 합이 분류별({@link #convertMonthly})과 어긋나므로, 같은 달 · 분류 · 통화 안에서 누적 합을 환산한 차이를 준다.
   */
  public static List<MonthContentTotal> convertContents(
      List<MonthContentTotal> rows, String base, Map<YearMonth, Map<String, BigDecimal>> rates) {
    var result = new ArrayList<MonthContentTotal>();
    var sums = new java.util.HashMap<String, BigDecimal>();
    for (var t : rows) {
      var monthRates = rates.getOrDefault(t.month(), Map.of());
      var key = t.month() + "|" + t.categoryId() + "|" + t.currency();
      var before = sums.getOrDefault(key, BigDecimal.ZERO);
      var after = before.add(t.amount());
      var converted = FxView.toBase(after, t.currency(), base, monthRates);
      if (converted != null) {
        sums.put(key, after);
        var amount = converted.subtract(FxView.toBase(before, t.currency(), base, monthRates));
        result.add(
            new MonthContentTotal(t.month(), t.content(), t.categoryId(), base, amount, t.count()));
      }
    }
    return result;
  }

  /** 큰 지출을 기준통화로. 환율이 없는 달의 외화 지출은 뺀다. */
  public static List<LargeExpense> convertLargest(
      List<LargeExpense> rows, String base, Map<YearMonth, Map<String, BigDecimal>> rates) {
    var result = new ArrayList<LargeExpense>();
    for (var t : rows) {
      var amount =
          FxView.toBase(t.amount(), t.currency(), base, rates.getOrDefault(t.month(), Map.of()));
      if (amount != null) {
        result.add(
            new LargeExpense(t.month(), t.date(), t.content(), t.categoryId(), base, amount));
      }
    }
    return result;
  }

  /** 기간 안에서 금액이 큰 지출 limit 건(같은 금액이면 최근 것부터). */
  public static List<LargeExpense> largest(List<LargeExpense> rows, Period slice, int limit) {
    return rows.stream()
        .filter(t -> slice.contains(t.month()))
        .sorted(
            java.util.Comparator.comparing(LargeExpense::amount)
                .thenComparing(LargeExpense::date)
                .reversed())
        .limit(limit)
        .toList();
  }

  /** 기간 안 달만 분류 · 통화별로 합친다(slices 의 입력). */
  public static List<CategoryTotal> sumCategories(List<MonthCategoryTotal> monthly, Period period) {
    var sums = new LinkedHashMap<String, CategoryTotal>();
    for (var t : monthly) {
      if (period.contains(t.month())) {
        sums.merge(
            t.categoryId() + "|" + t.currency(),
            new CategoryTotal(t.categoryId(), t.kind(), t.currency(), t.amount()),
            (a, b) ->
                new CategoryTotal(
                    a.categoryId(), a.kind(), a.currency(), a.amount().add(b.amount())));
      }
    }
    return new ArrayList<>(sums.values());
  }

  /** 조각 id → 금액(전기 대비 열이 찾아 쓴다). */
  public static Map<UUID, BigDecimal> amounts(List<Slice> slices) {
    var result = new LinkedHashMap<UUID, BigDecimal>();
    slices.forEach(s -> result.put(s.categoryId(), s.amount()));
    return result;
  }

  /** 증감률(%, 소수 첫째 자리). 이전 값이 없거나 0 이면 null(비교할 것이 없다). */
  public static BigDecimal change(BigDecimal now, BigDecimal before) {
    if (before == null || before.signum() == 0) {
      return null;
    }
    return percent(now.subtract(before), before.abs());
  }

  /** 차트 팔레트(stock-charts.ts ITEM_PALETTE)의 회색 - "그 외"처럼 분류가 아닌 것. 분류 색은 이 번호를 건너뛴다. */
  private static final int GREY = 9;

  /** 도넛에서 이 비중(%)보다 작은 조각은 "그 외 N개"로 묶는다(표에는 모두 남는다). */
  private static final BigDecimal DONUT_MIN = BigDecimal.valueOf(2);

  /** 도넛에 따로 그릴 조각 수(앞에서부터). 묶을 것이 하나뿐이면 묶지 않는다. */
  public static int donutShown(List<Slice> slices) {
    int shown = (int) slices.stream().filter(s -> s.percent().compareTo(DONUT_MIN) >= 0).count();
    return shown == 0 || slices.size() - shown < 2 ? slices.size() : shown;
  }

  /**
   * 도넛 차트 JSON(slices 와 같은 순서). 작은 조각은 하나로 묶는다. colors 는 조각, rowColors 는 표 줄의 팔레트 번호.
   *
   * @param order 화면 기간 전체의 조각(큰 것 먼저) - 여기서의 자리가 그 분류의 색이라 달 · 해 칸을 바꿔도 색이 같다(2026-12-17)
   */
  public static String doughnutJson(List<Slice> slices, List<Slice> order) {
    var ids = order.stream().map(Slice::categoryId).toList();
    int shown = donutShown(slices);
    var labels = new ArrayList<String>();
    var values = new ArrayList<String>();
    var rowColors = new ArrayList<String>();
    for (int i = 0; i < slices.size(); i++) {
      var s = slices.get(i);
      if (i < shown) {
        int rank = ids.indexOf(s.categoryId());
        labels.add(jsonString(s.name()));
        values.add(s.amount().stripTrailingZeros().toPlainString());
        rowColors.add(String.valueOf(rank < 0 ? GREY : color(rank)));
      } else {
        rowColors.add(String.valueOf(GREY));
      }
    }
    var colors = new ArrayList<>(rowColors.subList(0, shown));
    if (shown < slices.size()) {
      labels.add(jsonString(othersLabel(slices.size() - shown)));
      values.add(sum(slices.subList(shown, slices.size())).stripTrailingZeros().toPlainString());
      colors.add(String.valueOf(GREY));
    }
    return "{\"labels\":["
        + String.join(",", labels)
        + "],\"values\":["
        + String.join(",", values)
        + "],\"colors\":["
        + String.join(",", colors)
        + "],\"rowColors\":["
        + String.join(",", rowColors)
        + "]}";
  }

  private static int color(int rank) {
    return rank < GREY ? rank : rank + 1;
  }

  /** 묶은 것의 이름. 실제 분류 "기타"와 헷갈리지 않게 수를 적는다. */
  private static String othersLabel(int count) {
    return BookkeepingView.msg("bookkeeping.stats.kindTrend.other", String.valueOf(count));
  }

  /**
   * 현금흐름 차트 JSON: 수입 · 지출 막대와 순수입 선. prior 가 있으면 전년 수입 · 지출 점선을 더한다.
   *
   * <p>lower: 지출(1번 계열)은 아래 칸에 따로 그린다 - 한 축이면 수입이 훨씬 클 때 지출 막대가 보이지 않았다(2026-12-17).
   */
  public static String flowJson(
      List<FlowRow> rows,
      List<FlowRow> prior,
      String incomeLabel,
      String expenseLabel,
      String netLabel,
      String priorIncomeLabel,
      String priorExpenseLabel) {
    var series = new ArrayList<String>();
    series.add(seriesJson(incomeLabel, rows.stream().map(FlowRow::income).toList(), "bar", false));
    series.add(
        seriesJson(expenseLabel, rows.stream().map(FlowRow::expense).toList(), "bar", false));
    series.add(seriesJson(netLabel, rows.stream().map(FlowRow::net).toList(), "line", false));
    if (prior != null) {
      series.add(
          seriesJson(priorIncomeLabel, prior.stream().map(FlowRow::income).toList(), "line", true));
      series.add(
          seriesJson(
              priorExpenseLabel, prior.stream().map(FlowRow::expense).toList(), "line", true));
    }
    var labels = rows.stream().map(r -> jsonString(r.label())).toList();
    return "{\"lower\":1,\"labels\":["
        + String.join(",", labels)
        + "],\"series\":["
        + String.join(",", series)
        + "]}";
  }

  /**
   * 저축률 추이 JSON: 칸마다 저축률 선(수입 없는 칸은 끊긴다)과 기간 저축률 점선. percent: 세로축 · 툴팁을 % 로. 어느 칸에도 수입이 없으면 null.
   */
  public static String savingsJson(
      List<FlowRow> rows, FlowRow total, String rateLabel, String averageLabel) {
    var average = total.savingsRate();
    if (average == null) {
      return null;
    }
    return "{\"percent\":true,\"labels\":["
        + String.join(",", rows.stream().map(r -> jsonString(r.label())).toList())
        + "],\"series\":["
        + seriesJson(rateLabel, rows.stream().map(FlowRow::savingsRate).toList(), "line", false)
        + ","
        + seriesJson(averageLabel, rows.stream().map(r -> average).toList(), "line", true)
        + "]}";
  }

  /**
   * 분류별 추이 JSON(쌓은 막대): 기간 합이 큰 대분류 top 개를 칸마다, 나머지는 "그 외 N개" 하나로. 하나만 남으면 묶지 않는다. 그 종류의 내역이 없으면
   * null.
   *
   * @param monthly 표시 통화의 월 · 분류별 합(기간 밖 달은 버린다)
   */
  public static String kindTrendJson(
      List<MonthCategoryTotal> monthly,
      List<Category> categories,
      String currency,
      CategoryKind kind,
      Period period,
      int top) {
    var overall = slices(sumCategories(monthly, period), categories, currency, kind, null);
    if (overall.isEmpty()) {
      return null;
    }
    var shown = overall.size() > top + 1 ? overall.subList(0, top) : overall;
    var buckets = period.buckets();
    var columns = new ArrayList<List<BigDecimal>>();
    for (int i = 0; i <= shown.size(); i++) {
      columns.add(new ArrayList<>());
    }
    for (var b : buckets) {
      var inBucket =
          monthly.stream()
              .filter(t -> period.contains(t.month()) && period.bucket(t.month()).equals(b))
              .toList();
      var amounts =
          amounts(slices(sumCategories(inBucket, period), categories, currency, kind, null));
      var rest = amounts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
      for (int i = 0; i < shown.size(); i++) {
        var v = amounts.getOrDefault(shown.get(i).categoryId(), BigDecimal.ZERO);
        columns.get(i).add(v);
        rest = rest.subtract(v);
      }
      columns.get(shown.size()).add(rest);
    }
    var series = new ArrayList<String>();
    for (int i = 0; i < shown.size(); i++) {
      series.add(seriesJson(shown.get(i).name(), columns.get(i), "bar", false));
    }
    if (shown.size() < overall.size()) {
      var others =
          seriesJson(
              othersLabel(overall.size() - shown.size()), columns.get(shown.size()), "bar", false);
      series.add(others.substring(0, others.length() - 1) + ",\"color\":" + GREY + "}");
    }
    return "{\"stacked\":true,\"labels\":["
        + String.join(",", buckets.stream().map(StatsView::jsonString).toList())
        + "],\"series\":["
        + String.join(",", series)
        + "]}";
  }

  /** 막대 한 계열 차트 JSON(통계 월 보기의 일별 지출). */
  public static String barJson(List<String> labels, String label, List<BigDecimal> values) {
    return "{\"labels\":["
        + String.join(",", labels.stream().map(StatsView::jsonString).toList())
        + "],\"series\":["
        + seriesJson(label, values, "bar", false)
        + "]}";
  }

  /**
   * 날짜별 지출을 통계 통화 한 줄로. converted 면 그 달 환율로 기준통화에 더하고, 환율이 없는 외화는 빼고 missing 에. 아니면 display 통화만.
   * 수입은 0 으로 둔다(누적 지출 · 지출 달력만 쓴다).
   */
  public static List<DailyTotal> dailyExpense(
      List<DailyTotal> daily,
      String display,
      boolean converted,
      YearMonth month,
      Map<String, BigDecimal> rates,
      Set<String> missing) {
    var sums = new TreeMap<LocalDate, BigDecimal>();
    for (var t : daily) {
      BigDecimal v;
      if (converted) {
        v = FxView.toBase(t.expense(), t.currency(), display, rates);
        if (v == null) {
          if (t.expense().signum() != 0) {
            missing.add(t.currency() + " " + month);
          }
          continue;
        }
      } else if (t.currency().equals(display)) {
        v = t.expense();
      } else {
        continue;
      }
      sums.merge(t.date(), v, BigDecimal::add);
    }
    var result = new ArrayList<DailyTotal>();
    sums.forEach((d, v) -> result.add(new DailyTotal(d, display, BigDecimal.ZERO, v)));
    return result;
  }

  /**
   * 이번 달 누적 지출 JSON(선, 축은 0 부터): 이번 달은 입력한 날(until)까지, 지난달은 같은 순번의 날까지 겹치고, 월 예산이 있으면 수평 점선. 두 달 모두
   * 지출이 없으면 null.
   *
   * @param range 이번 가계부 월(칸 = 그 달의 날)
   * @param previous 지난 가계부 월 - 날 수가 다르면 짧은 쪽 뒤는 비운다
   */
  public static String burnUpJson(
      MonthRange range,
      List<DailyTotal> daily,
      MonthRange previous,
      List<DailyTotal> previousDaily,
      BigDecimal budget,
      LocalDate until,
      String currentLabel,
      String previousLabel,
      String budgetLabel) {
    var current = cumulative(range, daily, until);
    var before = cumulative(previous, previousDaily, previous.to());
    int days = current.size();
    if (Collections.max(nonNull(current)).signum() == 0
        && Collections.max(nonNull(before)).signum() == 0) {
      return null;
    }
    var labels = new ArrayList<String>();
    var shifted = new ArrayList<BigDecimal>();
    for (int i = 0; i < days; i++) {
      var d = range.from().plusDays(i);
      labels.add(jsonString(d.getMonthValue() + "." + d.getDayOfMonth()));
      shifted.add(i < before.size() ? before.get(i) : null);
    }
    var json =
        new StringBuilder("{\"zero\":true,\"labels\":[")
            .append(String.join(",", labels))
            .append("],\"series\":[")
            .append(seriesJson(currentLabel, current, "line", false))
            .append(",")
            .append(seriesJson(previousLabel, shifted, "line", true));
    if (budget != null) {
      json.append(",")
          .append(seriesJson(budgetLabel, Collections.nCopies(days, budget), "line", true));
    }
    return json.append("]}").toString();
  }

  /**
   * 연간 누적 지출 JSON(선, 축은 0 부터): 고른 해는 지난 달까지, 전년은 열두 달, 월 예산이 있으면 달마다 쌓은 점선. 두 해 모두 지출이 없으면 null.
   *
   * @param rows 고른 해의 달(1~12월) 칸
   * @param priorRows 전년 같은 달 칸(없으면 빈 목록)
   * @param passed 고른 해에서 내역을 입력한 달까지의 달 수 - 그 뒤는 비운다
   */
  public static String yearBurnUpJson(
      List<String> labels,
      List<FlowRow> rows,
      List<FlowRow> priorRows,
      BigDecimal monthBudget,
      long passed,
      String currentLabel,
      String previousLabel,
      String budgetLabel) {
    var current = new ArrayList<BigDecimal>();
    var before = new ArrayList<BigDecimal>();
    var sum = BigDecimal.ZERO;
    var priorSum = BigDecimal.ZERO;
    for (int i = 0; i < rows.size(); i++) {
      sum = sum.add(rows.get(i).expense());
      current.add(i < passed ? sum : null);
      priorSum = i < priorRows.size() ? priorSum.add(priorRows.get(i).expense()) : priorSum;
      before.add(i < priorRows.size() ? priorSum : null);
    }
    if (Collections.max(nonNull(current)).signum() == 0
        && Collections.max(nonNull(before)).signum() == 0) {
      return null;
    }
    var json =
        new StringBuilder("{\"zero\":true,\"labels\":[")
            .append(String.join(",", labels.stream().map(StatsView::jsonString).toList()))
            .append("],\"series\":[")
            .append(seriesJson(currentLabel, current, "line", false))
            .append(",")
            .append(seriesJson(previousLabel, before, "line", true));
    if (monthBudget != null) {
      var budget = new ArrayList<BigDecimal>();
      for (int i = 0; i < rows.size(); i++) {
        budget.add(monthBudget.multiply(BigDecimal.valueOf(i + 1L)));
      }
      json.append(",").append(seriesJson(budgetLabel, budget, "line", true));
    }
    return json.append("]}").toString();
  }

  /** 날마다 그날까지의 합. until 뒤(아직 오지 않은 날)는 null. */
  private static List<BigDecimal> cumulative(
      MonthRange range, List<DailyTotal> daily, LocalDate until) {
    var byDate = new HashMap<LocalDate, BigDecimal>();
    daily.forEach(t -> byDate.merge(t.date(), t.expense(), BigDecimal::add));
    var out = new ArrayList<BigDecimal>();
    var sum = BigDecimal.ZERO;
    for (var d = range.from(); !d.isAfter(range.to()); d = d.plusDays(1)) {
      sum = sum.add(byDate.getOrDefault(d, BigDecimal.ZERO));
      out.add(d.isAfter(until) ? null : sum);
    }
    return out;
  }

  private static List<BigDecimal> nonNull(List<BigDecimal> values) {
    var out = new ArrayList<BigDecimal>(List.of(BigDecimal.ZERO));
    values.stream().filter(java.util.Objects::nonNull).forEach(out::add);
    return out;
  }

  /** 지출 달력 칸의 진하기 0~4: 0 은 무지출, 나머지는 그 달 가장 큰 날에 견준 4등분. */
  public static int heatLevel(BigDecimal expense, BigDecimal max) {
    if (expense.signum() <= 0 || max.signum() <= 0) {
      return 0;
    }
    return Math.max(
        1, expense.multiply(BigDecimal.valueOf(4)).divide(max, 0, RoundingMode.CEILING).intValue());
  }

  /** 차트 칸마다 누를 주소(data-bk-links, 칸과 같은 순서). null 은 누를 곳 없음. */
  public static String linksJson(List<String> links) {
    return "["
        + String.join(",", links.stream().map(l -> l == null ? "null" : jsonString(l)).toList())
        + "]";
  }

  private static String seriesJson(
      String label, List<BigDecimal> values, String type, boolean dashed) {
    // null 은 칸을 비운다(선이 끊긴다 - 수입 없는 달의 저축률)
    var numbers =
        values.stream()
            .map(v -> v == null ? "null" : v.stripTrailingZeros().toPlainString())
            .toList();
    return "{\"label\":"
        + jsonString(label)
        + ",\"type\":\""
        + type
        + "\",\"dashed\":"
        + dashed
        + ",\"values\":["
        + String.join(",", numbers)
        + "]}";
  }

  static BigDecimal percent(BigDecimal amount, BigDecimal total) {
    return total.signum() == 0
        ? BigDecimal.ZERO
        : amount.multiply(BigDecimal.valueOf(100)).divide(total, 1, RoundingMode.HALF_UP);
  }

  static String jsonString(String s) {
    var b = new StringBuilder("\"");
    for (char ch : s.toCharArray()) {
      switch (ch) {
        case '"' -> b.append("\\\"");
        case '\\' -> b.append("\\\\");
        case '\n' -> b.append("\\n");
        case '\r' -> b.append("\\r");
        case '\t' -> b.append("\\t");
        default -> {
          if (ch < 0x20) {
            b.append(String.format("\\u%04x", (int) ch));
          } else {
            b.append(ch);
          }
        }
      }
    }
    return b.append('"').toString();
  }
}

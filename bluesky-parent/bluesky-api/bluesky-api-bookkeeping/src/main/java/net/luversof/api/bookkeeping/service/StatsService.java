package net.luversof.api.bookkeeping.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.stereotype.Service;

import net.luversof.api.bookkeeping.constant.BookkeepingErrorCode;
import net.luversof.api.bookkeeping.constant.CategoryKind;
import net.luversof.api.bookkeeping.domain.CategoryTotal;
import net.luversof.api.bookkeeping.domain.DailyTotal;
import net.luversof.api.bookkeeping.repository.AssetRepository;
import net.luversof.api.bookkeeping.repository.BookRepository;
import net.luversof.api.bookkeeping.repository.EntryQuery;

/** 월 화면 · 통계 화면 합계. 통화별로 따로 내고 환산하지 않는다(1차). MEMBER 이상. */
@Service
public class StatsService {

  /** 기간 통계 최대 길이(20년). */
  static final int MAX_TREND_MONTHS = 240;

  /** 한 달: 기간, 날짜별 합(달력), 분류별 합(원 그래프). */
  public record MonthStats(
      MonthRange range, List<DailyTotal> daily, List<CategoryTotal> categories) {}

  /** 월 · 통화별 수입 · 지출 합(막대 그래프). */
  public record MonthTotal(
      YearMonth month, String currency, BigDecimal income, BigDecimal expense) {}

  /** 가계부 월 · 분류 · 통화별 합(분류별 지출 기간 통계 · 분류 × 월 표). 0 인 칸은 없다. */
  public record MonthCategoryTotal(
      YearMonth month, UUID categoryId, CategoryKind kind, String currency, BigDecimal amount) {}

  /** 가계부 월 끝의 자산 잔액(자산 통화). 숨긴 자산도 낸다 - 지난 달에는 쓰였다. */
  /** 달 · 내용 · 분류 · 통화별 지출 합과 건수. 내용이 없는 내역은 content 가 null. */
  public record MonthContentTotal(
      YearMonth month,
      String content,
      UUID categoryId,
      String currency,
      BigDecimal amount,
      int count) {}

  public record AssetMonthBalance(YearMonth month, UUID assetId, BigDecimal balance) {}

  private final BookRepository bookRepository;
  private final EntryQuery entryQuery;
  private final BookAccess bookAccess;

  private final AssetRepository assetRepository;

  public StatsService(
      BookRepository bookRepository,
      EntryQuery entryQuery,
      BookAccess bookAccess,
      AssetRepository assetRepository) {
    this.assetRepository = assetRepository;
    this.bookRepository = bookRepository;
    this.entryQuery = entryQuery;
    this.bookAccess = bookAccess;
  }

  /** month 가 null 이면 오늘이 속한 가계부 월. */
  public MonthStats month(UUID bookId, UUID userId, YearMonth month) {
    bookAccess.requireMember(bookId, userId);
    var range = range(bookId, month);
    return new MonthStats(
        range,
        entryQuery.dailyTotals(bookId, range.from(), range.to()),
        entryQuery.categoryTotals(bookId, range.from(), range.to()));
  }

  /** start ~ end 달(양 끝 포함, 최대 240개월). end 가 null 이면 오늘이 속한 달. */
  public List<MonthTotal> trend(UUID bookId, UUID userId, YearMonth start, YearMonth end) {
    // 가계부를 읽기 전에 막는다 - 아니면 없는 가계부와 남의 가계부가 다른 오류로 구분된다
    bookAccess.requireMember(bookId, userId);
    var last = end == null ? range(bookId, null).month() : end;
    var months = start == null ? 0 : ChronoUnit.MONTHS.between(start, last) + 1;
    if (months < 1 || months > MAX_TREND_MONTHS) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
    return trend(bookId, userId, last, (int) months);
  }

  /** start ~ end 달(양 끝 포함, 최대 240개월)의 달 · 분류 · 통화별 합. */
  public List<MonthCategoryTotal> categories(
      UUID bookId, UUID userId, YearMonth start, YearMonth end) {
    return categories(bookId, userId, start, end, null, null, null);
  }

  /**
   * 조건을 건 분류별 합(분석 화면).
   *
   * @param assetIds 이 자산들의 내역만. 은행이면 연결된 체크카드 내역까지(잔액과 같은 규칙 - AssetService.balanceSources). null
   *     이거나 비면 조건 없음
   * @param q 내용 · 메모 부분 일치, 비면 조건 없음
   * @param endDays end 달은 앞에서 이만큼의 날만 센다(진행 중인 달을 전월 같은 날까지와 견줄 때). null 이면 달 전체
   */
  public List<MonthCategoryTotal> categories(
      UUID bookId,
      UUID userId,
      YearMonth start,
      YearMonth end,
      List<UUID> assetIds,
      String q,
      Integer endDays) {
    bookAccess.requireMember(bookId, userId);
    var sources = sources(bookId, assetIds);
    requireRange(start, end);
    int startDay = startDay(bookId);
    var first = MonthRange.of(start, startDay);
    var last = MonthRange.of(end, startDay);
    var sums = new TreeMap<String, MonthCategoryTotal>();
    for (var d :
        entryQuery.categoryDailyTotals(bookId, first.from(), lastDay(last, endDays), sources, q)) {
      var month = MonthRange.monthOf(d.date(), startDay);
      sums.merge(
          month + "|" + d.categoryId() + "|" + d.currency(),
          new MonthCategoryTotal(month, d.categoryId(), d.kind(), d.currency(), d.amount()),
          (a, b) ->
              new MonthCategoryTotal(
                  a.month(), a.categoryId(), a.kind(), a.currency(), a.amount().add(b.amount())));
    }
    return new ArrayList<>(sums.values());
  }

  /** 내용(가게)별 지출. 조건은 {@link #categories} 와 같다. */
  public List<MonthContentTotal> contents(
      UUID bookId,
      UUID userId,
      YearMonth start,
      YearMonth end,
      List<UUID> assetIds,
      String q,
      Integer endDays) {
    bookAccess.requireMember(bookId, userId);
    var sources = sources(bookId, assetIds);
    requireRange(start, end);
    int startDay = startDay(bookId);
    var first = MonthRange.of(start, startDay);
    var last = MonthRange.of(end, startDay);
    var sums = new java.util.LinkedHashMap<List<Object>, MonthContentTotal>();
    for (var d :
        entryQuery.contentDailyTotals(bookId, first.from(), lastDay(last, endDays), sources, q)) {
      var month = MonthRange.monthOf(d.date(), startDay);
      sums.merge(
          java.util.Arrays.asList(month, d.content(), d.categoryId(), d.currency()),
          new MonthContentTotal(
              month, d.content(), d.categoryId(), d.currency(), d.amount(), d.count()),
          (a, b) ->
              new MonthContentTotal(
                  a.month(),
                  a.content(),
                  a.categoryId(),
                  a.currency(),
                  a.amount().add(b.amount()),
                  a.count() + b.count()));
    }
    return new ArrayList<>(sums.values());
  }

  /** 달마다 금액이 큰 지출(통화별 {@value #LARGEST_PER_MONTH}건). month 는 가계부 달. */
  public record LargeExpense(
      YearMonth month,
      LocalDate date,
      String content,
      UUID categoryId,
      String currency,
      BigDecimal amount) {}

  /** 여러 달의 큰 지출도 달마다의 큰 지출 안에 있으므로, 화면이 보일 만큼만 달마다 준다. */
  private static final int LARGEST_PER_MONTH = 5;

  /** 큰 지출. 조건은 {@link #categories} 와 같고, 분류는 여기서 거른다(고른 뒤에 거르면 모자란다). */
  public List<LargeExpense> largest(
      UUID bookId,
      UUID userId,
      YearMonth start,
      YearMonth end,
      List<UUID> assetIds,
      List<UUID> categoryIds,
      String q) {
    bookAccess.requireMember(bookId, userId);
    var sources = sources(bookId, assetIds);
    requireRange(start, end);
    int startDay = startDay(bookId);
    return entryQuery
        .largestExpenses(
            bookId,
            MonthRange.of(start, startDay).from(),
            MonthRange.of(end, startDay).to(),
            startDay,
            sources,
            categoryIds,
            q,
            LARGEST_PER_MONTH)
        .stream()
        .map(e ->
            new LargeExpense(
                MonthRange.monthOf(e.date(), startDay),
                e.date(),
                e.content(),
                e.categoryId(),
                e.currency(),
                e.amount()))
        .toList();
  }

  private static LocalDate lastDay(MonthRange month, Integer days) {
    if (days == null) {
      return month.to();
    }
    if (days < 1 || days > 31) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
    var day = month.from().plusDays(days - 1L);
    return day.isBefore(month.to()) ? day : month.to();
  }

  /** 고른 자산과 연결된 체크카드. 고르지 않았으면 null. */
  private List<UUID> sources(UUID bookId, List<UUID> assetIds) {
    if (assetIds == null || assetIds.isEmpty()) {
      return null;
    }
    var byAsset =
        AssetService.balanceSources(assetRepository.findByBookIdOrderByDisplayOrder(bookId));
    var union = new java.util.LinkedHashSet<UUID>();
    for (var assetId : assetIds) {
      var ids = byAsset.get(assetId);
      if (ids == null) {
        throw BookkeepingErrorCode.INVALID_REQUEST.exception();
      }
      union.addAll(ids);
    }
    return List.copyOf(union);
  }

  private static void requireRange(YearMonth start, YearMonth end) {
    if (start == null
        || end == null
        || start.isAfter(end)
        || ChronoUnit.MONTHS.between(start, end) + 1 > MAX_TREND_MONTHS) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
  }

  /**
   * start ~ end 달(양 끝 포함, 최대 240개월)마다 그 달 끝의 자산별 잔액 = openingBalance + 그때까지 내역 증감. 은행은 연결된 체크카드 사용도
   * 뺀다 (AssetService.balanceSources).
   */
  public List<AssetMonthBalance> balances(
      UUID bookId, UUID userId, YearMonth start, YearMonth end) {
    bookAccess.requireMember(bookId, userId);
    if (start == null
        || end == null
        || start.isAfter(end)
        || ChronoUnit.MONTHS.between(start, end) + 1 > MAX_TREND_MONTHS) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
    int startDay = startDay(bookId);
    var first = MonthRange.of(start, startDay);
    var byMonth = new HashMap<String, BigDecimal>(); // 달|자산 → 그 달 증감
    var running = new HashMap<UUID, BigDecimal>(); // start 앞까지 쌓인 증감
    for (var d : entryQuery.dailyBalanceDeltas(bookId, MonthRange.of(end, startDay).to())) {
      if (d.date().isBefore(first.from())) {
        running.merge(d.assetId(), d.delta(), BigDecimal::add);
      } else {
        byMonth.merge(
            MonthRange.monthOf(d.date(), startDay) + "|" + d.assetId(), d.delta(), BigDecimal::add);
      }
    }
    var result = new ArrayList<AssetMonthBalance>();
    var assets = assetRepository.findByBookIdOrderByDisplayOrder(bookId);
    var sources = AssetService.balanceSources(assets);
    for (var a : assets) {
      var ids = sources.get(a.id());
      var balance = a.openingBalance();
      for (var id : ids) {
        balance = balance.add(running.getOrDefault(id, BigDecimal.ZERO));
      }
      for (var m = start; !m.isAfter(end); m = m.plusMonths(1)) {
        for (var id : ids) {
          balance = balance.add(byMonth.getOrDefault(m + "|" + id, BigDecimal.ZERO));
        }
        result.add(new AssetMonthBalance(m, a.id(), balance));
      }
    }
    return result;
  }

  /** end 까지 months 개월(1~240). 내역이 있는 통화마다 모든 달을 채운다(없는 달은 0). */
  public List<MonthTotal> trend(UUID bookId, UUID userId, YearMonth end, int months) {
    bookAccess.requireMember(bookId, userId);
    if (months < 1 || months > MAX_TREND_MONTHS) {
      throw BookkeepingErrorCode.INVALID_REQUEST.exception();
    }
    int startDay = startDay(bookId);
    var last = range(startDay, end);
    var first = MonthRange.of(last.month().minusMonths(months - 1L), startDay);

    var sums = new HashMap<String, BigDecimal[]>(); // 값: [0] 수입, [1] 지출
    var currencies = new TreeSet<String>();
    for (var d : entryQuery.dailyTotals(bookId, first.from(), last.to())) {
      currencies.add(d.currency());
      var sum =
          sums.computeIfAbsent(
              key(MonthRange.monthOf(d.date(), startDay), d.currency()),
              k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      sum[0] = sum[0].add(d.income());
      sum[1] = sum[1].add(d.expense());
    }
    var result = new ArrayList<MonthTotal>();
    for (var m = first.month(); !m.isAfter(last.month()); m = m.plusMonths(1)) {
      for (var currency : currencies) {
        var sum = sums.get(key(m, currency));
        result.add(
            sum == null
                ? new MonthTotal(m, currency, BigDecimal.ZERO, BigDecimal.ZERO)
                : new MonthTotal(m, currency, sum[0], sum[1]));
      }
    }
    return result;
  }

  private MonthRange range(UUID bookId, YearMonth month) {
    return range(startDay(bookId), month);
  }

  private static MonthRange range(int startDay, YearMonth month) {
    var m = month == null ? MonthRange.monthOf(LocalDate.now(), startDay) : month;
    return MonthRange.of(m, startDay);
  }

  private int startDay(UUID bookId) {
    return bookRepository
        .findById(bookId)
        .orElseThrow(BookkeepingErrorCode.NOT_EXIST_BOOK::exception)
        .monthStartDay();
  }

  private static String key(YearMonth month, String currency) {
    return month + "|" + currency;
  }
}

package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.FxRateClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthTotal;
import net.luversof.web.gate.bookkeeping.support.FxView;
import net.luversof.web.gate.bookkeeping.support.StatsView;

/**
 * 분석 화면(개요 · 수입 · 지출 · 분류별) 공통: 기간 합을 받아 통화를 고른다. "기준통화 환산"이면 달마다 그 달 환율로 바꾼다.
 *
 * <p>환율은 기간을 한 번에 받는다(달마다 부르면 긴 기간에 수백 번이 된다).
 */
@Component
class BookkeepingStatsLoader {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingStatsLoader.class);

  /**
   * 고른 통화의 행들.
   *
   * @param currency 고른 값(통화 또는 StatsView.CONVERTED)
   * @param displayCurrency 행의 통화(환산이면 기준통화)
   * @param fxMissing 환산일 때 환율이 없어 뺀 "USD 2026-11" 들, 아니면 null
   * @param all 통화를 고르기 전 행 전부(통계 요약 아래 통화별 합계)
   */
  record Picked<T>(
      List<String> currencies,
      String currency,
      String displayCurrency,
      List<T> rows,
      List<String> fxMissing,
      List<T> all) {

    boolean converted() {
      return StatsView.CONVERTED.equals(currency);
    }
  }

  private final StatsClient statsClient;
  private final FxRateClient fxRateClient;
  private final ExecutorService remoteCalls;

  BookkeepingStatsLoader(
      StatsClient statsClient,
      FxRateClient fxRateClient,
      @Qualifier("stockRemoteCallExecutor") ExecutorService remoteCalls) {
    this.statsClient = statsClient;
    this.fxRateClient = fxRateClient;
    this.remoteCalls = remoteCalls;
  }

  /** 서로 기다릴 까닭이 없는 조회를 함께 부른다. */
  <T> CompletableFuture<T> async(java.util.function.Supplier<T> call) {
    return CompletableFuture.supplyAsync(call, remoteCalls);
  }

  /** start ~ end 월별 수입 · 지출. */
  Picked<MonthTotal> flow(
      UUID bookId, UUID userId, Book book, YearMonth start, YearMonth end, String requested) {
    var all = statsClient.trendRange(bookId, userId, start.toString(), end.toString());
    return pick(
        bookId,
        userId,
        book,
        start,
        end,
        requested,
        all,
        MonthTotal::currency,
        (rates, missing) -> StatsView.convertTrend(all, book.baseCurrency(), rates, missing),
        currency -> StatsView.trend(all, currency));
  }

  /** start ~ end 월 · 분류별 합. */
  Picked<MonthCategoryTotal> categories(
      UUID bookId, UUID userId, Book book, YearMonth start, YearMonth end, String requested) {
    return categories(bookId, userId, book, start, end, requested, List.of(), null, null);
  }

  /** 조건(자산 여럿 · 검색어)을 건 월 · 분류별 합. 둘 다 비면 조건 없음. */
  Picked<MonthCategoryTotal> categories(
      UUID bookId,
      UUID userId,
      Book book,
      YearMonth start,
      YearMonth end,
      String requested,
      List<UUID> assetIds,
      String q,
      Integer endDays) {
    var all =
        assetIds.isEmpty() && q == null && endDays == null
            ? statsClient.categories(bookId, userId, start.toString(), end.toString())
            : statsClient.categories(
                bookId, userId, start.toString(), end.toString(), assetIds, q, endDays);
    return pick(
        bookId,
        userId,
        book,
        start,
        end,
        requested,
        all,
        MonthCategoryTotal::currency,
        (rates, missing) -> StatsView.convertMonthly(all, book.baseCurrency(), rates, missing),
        currency -> all.stream().filter(t -> t.currency().equals(currency)).toList());
  }

  /** 조건을 건 월 · 내용(가게)별 지출을 이미 고른 통화로. 곁가지라 못 받으면 null(구역을 뺀다). */
  List<StatsClient.MonthContentTotal> contents(
      UUID bookId,
      UUID userId,
      Book book,
      YearMonth start,
      YearMonth end,
      String currency,
      List<UUID> assetIds,
      String q,
      Integer endDays) {
    try {
      var all =
          statsClient.contents(
              bookId, userId, start.toString(), end.toString(), assetIds, q, endDays);
      return StatsView.CONVERTED.equals(currency)
          ? StatsView.convertContents(all, book.baseCurrency(), rates(bookId, userId, start, end))
          : all.stream().filter(t -> t.currency().equals(currency)).toList();
    } catch (RuntimeException e) {
      log.warn("bookkeeping contents unavailable: {} ~ {}", start, end, e);
      return null;
    }
  }

  /** 조건을 건 달마다의 큰 지출을 이미 고른 통화로. 곁가지라 못 받으면 비운다(구역을 뺀다). */
  List<StatsClient.LargeExpense> largest(
      UUID bookId,
      UUID userId,
      Book book,
      YearMonth start,
      YearMonth end,
      String currency,
      List<UUID> assetIds,
      List<UUID> categoryIds,
      String q) {
    try {
      var all =
          statsClient.largest(
              bookId, userId, start.toString(), end.toString(), assetIds, categoryIds, q);
      return StatsView.CONVERTED.equals(currency)
          ? StatsView.convertLargest(all, book.baseCurrency(), rates(bookId, userId, start, end))
          : all.stream().filter(t -> t.currency().equals(currency)).toList();
    } catch (RuntimeException e) {
      log.warn("bookkeeping largest expenses unavailable: {} ~ {}", start, end, e);
      return List.of();
    }
  }

  private interface Converter<T> {
    List<T> convert(Map<YearMonth, Map<String, BigDecimal>> rates, TreeSet<String> missing);
  }

  private <T> Picked<T> pick(
      UUID bookId,
      UUID userId,
      Book book,
      YearMonth start,
      YearMonth end,
      String requested,
      List<T> all,
      Function<T, String> currencyOf,
      Converter<T> converter,
      Function<String, List<T>> filter) {
    var currencies = all.stream().map(currencyOf).distinct().sorted().toList();
    var base = book.baseCurrency();
    if (StatsView.CONVERTED.equals(requested) && currencies.size() > 1) {
      var missing = new TreeSet<String>();
      var rows = converter.convert(rates(bookId, userId, start, end), missing);
      return new Picked<>(currencies, StatsView.CONVERTED, base, rows, List.copyOf(missing), all);
    }
    var picked = StatsView.pickCurrency(requested, currencies, base);
    return new Picked<>(currencies, picked, picked, filter.apply(picked), null, all);
  }

  /** 가계부 월 하나의 날짜 범위(월 시작일을 따른다). */
  StatsClient.MonthRange monthRange(UUID bookId, UUID userId, YearMonth month) {
    return statsClient.month(bookId, userId, month.toString()).range();
  }

  /** 가계부 월 하나의 날짜 범위와 날짜별 합(통화별, 조건 없음). */
  StatsClient.MonthStats month(UUID bookId, UUID userId, YearMonth month) {
    return statsClient.month(bookId, userId, month.toString());
  }

  /** 가계부 월 여러 개를 동시에 받는다(서로 독립인 /month 호출, 순서는 months 그대로). 하나라도 실패하면 RuntimeException. */
  Map<YearMonth, StatsClient.MonthStats> months(UUID bookId, UUID userId, List<YearMonth> months) {
    var calls =
        months.stream()
            .map(m -> CompletableFuture.supplyAsync(() -> month(bookId, userId, m), remoteCalls))
            .toList();
    var out = new java.util.LinkedHashMap<YearMonth, StatsClient.MonthStats>();
    for (int i = 0; i < months.size(); i++) {
      out.put(months.get(i), calls.get(i).join());
    }
    return out;
  }

  /** start ~ end 월말 자산 잔액. */
  List<StatsClient.AssetMonthBalance> balances(
      UUID bookId, UUID userId, YearMonth start, YearMonth end) {
    return statsClient.balances(bookId, userId, start.toString(), end.toString());
  }

  /** 못 불러오면 빈 표(외화는 모두 "환율 없음"으로 빠진다). */
  Map<YearMonth, Map<String, BigDecimal>> rates(
      UUID bookId, UUID userId, YearMonth start, YearMonth end) {
    try {
      return FxView.ratesByMonth(
          fxRateClient.range(bookId, userId, start.toString(), end.toString()));
    } catch (RuntimeException e) {
      log.warn("bookkeeping fx rates unavailable: {} ~ {}", start, end, e);
      return Map.of();
    }
  }
}

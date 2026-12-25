package net.luversof.web.gate.bookkeeping.httpexchange;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import net.luversof.web.gate.bookkeeping.constant.CategoryKind;

/** api-bookkeeping 합계(통화별, 환산 없음). month · end 는 "2026-11", null 이면 오늘이 속한 가계부 월. */
@HttpExchange("/api/books/{bookId}/stats")
public interface StatsClient {

  /** 가계부 한 달(양 끝 포함). 월 시작일 25 면 2026-11 = 10-25 ~ 11-24. */
  record MonthRange(YearMonth month, LocalDate from, LocalDate to) {}

  record DailyTotal(LocalDate date, String currency, BigDecimal income, BigDecimal expense) {}

  /** 내역이 가리킨 분류 그대로. 대분류로 묶는 건 화면이 parentId 로 한다. */
  record CategoryTotal(UUID categoryId, CategoryKind kind, String currency, BigDecimal amount) {}

  record MonthStats(MonthRange range, List<DailyTotal> daily, List<CategoryTotal> categories) {}

  record MonthTotal(YearMonth month, String currency, BigDecimal income, BigDecimal expense) {}

  /** 가계부 월 끝의 자산 잔액(자산 통화). */
  record AssetMonthBalance(YearMonth month, UUID assetId, BigDecimal balance) {}

  /** 가계부 월 · 분류 · 통화별 합. 0 인 칸은 없다. */
  record MonthCategoryTotal(
      YearMonth month, UUID categoryId, CategoryKind kind, String currency, BigDecimal amount) {}

  /** 가계부 월 · 내용(가게) · 분류 · 통화별 지출. 내용 없는 내역은 content 가 null. */
  record MonthContentTotal(
      YearMonth month,
      String content,
      UUID categoryId,
      String currency,
      BigDecimal amount,
      int count) {}

  /** 지출 한 건. 내용 없는 내역은 content 가 null. */
  record LargeExpense(
      YearMonth month,
      java.time.LocalDate date,
      String content,
      UUID categoryId,
      String currency,
      BigDecimal amount) {}

  /** 달 · 통화마다 금액이 큰 지출 5건. 분류는 소분류까지 펼쳐 보낸다. */
  @GetExchange("/largest")
  List<LargeExpense> largest(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam String start,
      @RequestParam String end,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
      @RequestParam(name = "categoryId", required = false) List<UUID> categoryIds,
      @RequestParam(required = false) String q);

  /** 내용(가게)별 지출. 조건은 categories 와 같다. */
  @GetExchange("/contents")
  List<MonthContentTotal> contents(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam String start,
      @RequestParam String end,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) Integer endDays);

  @GetExchange("/month")
  MonthStats month(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam(required = false) String month);

  /** 내역이 있는 통화마다 모든 달을 채운다(없는 달은 0). months 1~36. */
  @GetExchange("/trend")
  List<MonthTotal> trend(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam(required = false) String end,
      @RequestParam int months);

  /** start ~ end(양 끝 포함, 최대 240개월). 내역이 있는 통화마다 모든 달을 채운다. */
  @GetExchange("/trend")
  List<MonthTotal> trendRange(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam String start,
      @RequestParam String end);

  /** start ~ end(양 끝 포함, 최대 240개월) 달마다 그 달 끝의 자산별 잔액. 숨긴 자산 포함. */
  @GetExchange("/balances")
  List<AssetMonthBalance> balances(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam String start,
      @RequestParam String end);

  /** start ~ end(양 끝 포함, 최대 240개월)의 달 · 분류 · 통화별 합. */
  @GetExchange("/categories")
  List<MonthCategoryTotal> categories(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam String start,
      @RequestParam String end);

  /**
   * categories 에 조건을 건 것. 자산이 여럿이면 "또는"이고 은행이면 연결된 체크카드까지, q 는 내용 · 메모 부분 일치. 비면 조건 없음. endDays 를
   * 주면 마지막 달은 앞에서 그만큼의 날만.
   */
  @GetExchange("/categories")
  List<MonthCategoryTotal> categories(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam String start,
      @RequestParam String end,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) Integer endDays);
}

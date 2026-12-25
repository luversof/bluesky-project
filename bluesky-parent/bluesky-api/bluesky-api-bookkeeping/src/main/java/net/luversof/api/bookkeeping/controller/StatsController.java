package net.luversof.api.bookkeeping.controller;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import net.luversof.api.bookkeeping.service.StatsService;
import net.luversof.api.bookkeeping.service.StatsService.AssetMonthBalance;
import net.luversof.api.bookkeeping.service.StatsService.MonthCategoryTotal;
import net.luversof.api.bookkeeping.service.StatsService.MonthStats;
import net.luversof.api.bookkeeping.service.StatsService.MonthTotal;

/**
 * 가계부 통계
 *
 * <p>month · end 는 "2026-11" 형식이고 비우면 오늘이 속한 가계부 월.
 */
@RestController
@RequestMapping(value = "/api/books/{bookId}/stats", produces = MediaType.APPLICATION_JSON_VALUE)
public class StatsController {

  private final StatsService statsService;

  public StatsController(StatsService statsService) {
    this.statsService = statsService;
  }

  /**
   * 월 합계 조회
   *
   * <p>통화별 합계.
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param month 가계부 월, 비우면 오늘이 속한 달
   * @return 월 합계
   */
  @GetMapping("/month")
  public MonthStats month(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam(required = false) YearMonth month) {
    return statsService.month(bookId, userId, month);
  }

  /**
   * 월별 합계 추이 조회
   *
   * <p>내역이 있는 통화마다 모든 달을 채운다(없는 달은 0).
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param start 첫 달, 있으면 months 대신 start ~ end(최대 240개월)
   * @param end 마지막 달, 비우면 오늘이 속한 달
   * @param months 개월 수(1~240, 기본 12)
   * @return 통화 · 월별 합계
   */
  @GetMapping("/trend")
  public List<MonthTotal> trend(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam(required = false) YearMonth start,
      @RequestParam(required = false) YearMonth end,
      @RequestParam(defaultValue = "12") int months) {
    return start == null
        ? statsService.trend(bookId, userId, end, months)
        : statsService.trend(bookId, userId, start, end);
  }

  /**
   * 기간 자산 잔액 조회
   *
   * <p>달마다 그 가계부 월 끝의 자산별 잔액(자산 통화). 숨긴 자산도 포함.
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param start 첫 달
   * @param end 마지막 달(양 끝 포함, 최대 240개월)
   * @return 월 · 자산별 잔액
   */
  @GetMapping("/balances")
  public List<AssetMonthBalance> balances(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam YearMonth start,
      @RequestParam YearMonth end) {
    return statsService.balances(bookId, userId, start, end);
  }

  /**
   * 기간 분류별 합계 조회
   *
   * <p>가계부 월 · 분류 · 통화별 합. 합이 없는 칸은 빠진다.
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param start 첫 달
   * @param end 마지막 달(양 끝 포함, 최대 240개월)
   * @param assetIds 이 자산들의 내역만(은행이면 연결된 체크카드 내역까지), 없으면 전부
   * @param q 내용 · 메모 부분 일치, 없으면 전부
   * @param endDays 마지막 달은 앞에서 이만큼의 날만(1~31), 없으면 달 전체
   * @return 월 · 분류 · 통화별 합계
   */
  @GetMapping("/categories")
  public List<MonthCategoryTotal> categories(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam YearMonth start,
      @RequestParam YearMonth end,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) Integer endDays) {
    return statsService.categories(bookId, userId, start, end, assetIds, q, endDays);
  }

  /** 월 · 내용(가게) · 분류 · 통화별 지출 합과 건수. 조건은 /categories 와 같다. */
  @GetMapping("/contents")
  public List<StatsService.MonthContentTotal> contents(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam YearMonth start,
      @RequestParam YearMonth end,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) Integer endDays) {
    return statsService.contents(bookId, userId, start, end, assetIds, q, endDays);
  }

  /** 달 · 통화마다 금액이 큰 지출 5건. 조건은 /categories 와 같고 분류로도 거른다. */
  @GetMapping("/largest")
  public List<StatsService.LargeExpense> largest(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam YearMonth start,
      @RequestParam YearMonth end,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
      @RequestParam(name = "categoryId", required = false) List<UUID> categoryIds,
      @RequestParam(required = false) String q) {
    return statsService.largest(bookId, userId, start, end, assetIds, categoryIds, q);
  }
}

package net.luversof.api.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import net.luversof.api.bookkeeping.domain.BookRecurring;
import net.luversof.api.bookkeeping.domain.Entry;
import net.luversof.api.bookkeeping.service.RecurringService;
import net.luversof.api.bookkeeping.service.RecurringService.Due;
import net.luversof.api.bookkeeping.service.RecurringService.RecurringCommand;
import net.luversof.api.bookkeeping.service.RecurringService.Skip;

/**
 * 가계부 반복 내역
 *
 * <p>자동으로 넣지 않는다 - 도래한 회차를 사용자가 넣는다. 날짜는 yyyy-MM-dd.
 */
@RestController
@RequestMapping(
    value = "/api/books/{bookId}/recurrings",
    produces = MediaType.APPLICATION_JSON_VALUE)
public class RecurringController {

  private final RecurringService recurringService;

  public RecurringController(RecurringService recurringService) {
    this.recurringService = recurringService;
  }

  /**
   * 반복 내역 목록 조회
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @return 반복 내역 틀
   */
  @GetMapping
  public List<BookRecurring> list(@PathVariable UUID bookId, @RequestParam UUID userId) {
    return recurringService.list(bookId, userId);
  }

  /**
   * 반복 내역 생성
   *
   * <p>내역과 같은 규칙으로 검증한다.
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param command 주기 · 시작일 · 내역 값
   * @return 만든 틀
   */
  @PostMapping
  public BookRecurring create(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestBody RecurringCommand command) {
    return recurringService.create(bookId, userId, command);
  }

  /**
   * 반복 내역 수정
   *
   * <p>종류 · 주기 · 시작일은 바꾸지 않는다(보내도 무시한다). 이미 넣은 내역은 그대로다.
   *
   * @param bookId 가계부 id
   * @param recurringId 반복 내역 id
   * @param userId 요청한 사용자
   * @param command 바꿀 값
   * @return 바꾼 반복 내역
   */
  @PutMapping("/{recurringId}")
  public BookRecurring update(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestBody RecurringCommand command) {
    return recurringService.update(bookId, userId, recurringId, command);
  }

  /**
   * 건너뛴 회차 목록 조회
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @return 건너뛴 회차, 최근 것부터
   */
  @GetMapping("/skips")
  public List<Skip> skips(@PathVariable UUID bookId, @RequestParam UUID userId) {
    return recurringService.skips(bookId, userId);
  }

  /**
   * 건너뛴 회차 되돌리기
   *
   * @param bookId 가계부 id
   * @param recurringId 반복 내역 id
   * @param userId 요청한 사용자
   * @param date 되돌릴 회차 날짜
   */
  @PostMapping("/{recurringId}/unskip")
  public void unskip(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    recurringService.unskip(bookId, userId, recurringId, date);
  }

  /**
   * 반복 내역 삭제
   *
   * <p>이미 넣은 내역은 남는다.
   *
   * @param bookId 가계부 id
   * @param recurringId 틀 id
   * @param userId 요청한 사용자
   */
  @DeleteMapping("/{recurringId}")
  public void delete(
      @PathVariable UUID bookId, @PathVariable UUID recurringId, @RequestParam UUID userId) {
    recurringService.delete(bookId, userId, recurringId);
  }

  /**
   * 넣지 않은 회차 조회
   *
   * <p>기간(최대 400 일) 안에서 아직 내역으로 넣지 않은 회차.
   */
  @GetMapping("/due")
  public List<Due> due(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return recurringService.due(bookId, userId, from, to);
  }

  /**
   * 회차를 내역으로 등록
   *
   * <p>회차가 아니면 NOT_RECURRING_OCCURRENCE, 이미 넣었으면 RECURRING_ALREADY_DONE 오류.
   *
   * @param bookId 가계부 id
   * @param recurringId 틀 id
   * @param userId 요청한 사용자
   * @param date 회차 날짜
   * @param amount 이번만 다른 금액, 없으면 틀의 금액
   * @return 넣은 내역
   */
  @PostMapping("/{recurringId}/confirm")
  public Entry confirm(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(required = false) BigDecimal amount) {
    return recurringService.confirm(bookId, userId, recurringId, date, amount);
  }

  /**
   * 회차 건너뛰기
   *
   * <p>내역을 넣지 않고 끝낸다. 오류는 등록과 같다.
   *
   * @param bookId 가계부 id
   * @param recurringId 틀 id
   * @param userId 요청한 사용자
   * @param date 회차 날짜
   */
  @PostMapping("/{recurringId}/skip")
  public void skip(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    recurringService.skip(bookId, userId, recurringId, date);
  }
}

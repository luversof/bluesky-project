package net.luversof.web.gate.bookkeeping.httpexchange;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

import net.luversof.web.gate.bookkeeping.constant.EntryType;

/** api-bookkeeping 반복 내역. 자동으로 넣지 않는다 - 화면이 회차를 보여 주고 사용자가 넣는다. 날짜 인자는 yyyy-MM-dd 문자열. */
@HttpExchange(
    url = "/api/books/{bookId}/recurrings",
    contentType = MediaType.APPLICATION_JSON_VALUE)
public interface RecurringClient {

  /** cycle: MONTHLY · WEEKLY · YEARLY. 주기에 맞는 칸만 채워져 있다. */
  record Recurring(
      UUID id,
      UUID bookId,
      EntryType type,
      BigDecimal amount,
      BigDecimal toAmount,
      UUID assetId,
      UUID toAssetId,
      UUID categoryId,
      String content,
      String memo,
      String cycle,
      Integer dayOfMonth,
      Integer dayOfWeek,
      Integer monthOfYear,
      LocalDate startDate,
      LocalDate endDate,
      UUID createdBy,
      Instant createdDate) {}

  record Skip(UUID recurringId, LocalDate date) {}

  record RecurringCommand(
      EntryType type,
      BigDecimal amount,
      BigDecimal toAmount,
      UUID assetId,
      UUID toAssetId,
      UUID categoryId,
      String content,
      String memo,
      String cycle,
      Integer dayOfMonth,
      Integer dayOfWeek,
      Integer monthOfYear,
      LocalDate startDate,
      LocalDate endDate) {}

  /** 아직 넣지 않은 회차. */
  record Due(Recurring recurring, LocalDate date) {}

  @GetExchange
  List<Recurring> list(@PathVariable UUID bookId, @RequestParam UUID userId);

  @PostExchange
  Recurring create(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestBody RecurringCommand command);

  /** 종류 · 주기 · 시작일은 보내도 바뀌지 않는다. */
  @PutExchange("/{recurringId}")
  Recurring update(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestBody RecurringCommand command);

  /** 건너뛴 회차, 최근 것부터. */
  @GetExchange("/skips")
  List<Skip> skips(@PathVariable UUID bookId, @RequestParam UUID userId);

  /** 건너뛴 회차를 다시 예정으로 돌린다. */
  @PostExchange("/{recurringId}/unskip")
  void unskip(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestParam String date);

  @DeleteExchange("/{recurringId}")
  void delete(@PathVariable UUID bookId, @PathVariable UUID recurringId, @RequestParam UUID userId);

  @GetExchange("/due")
  List<Due> due(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam String from,
      @RequestParam String to);

  /** 내역을 넣지 않고 회차를 끝낸다. */
  @PostExchange("/{recurringId}/skip")
  void skip(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestParam String date);

  /** amount 는 이번만 다른 금액(쉼표 없는 숫자), null 이면 틀의 금액. */
  @PostExchange("/{recurringId}/confirm")
  EntryClient.Entry confirm(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam UUID userId,
      @RequestParam String date,
      @RequestParam(required = false) String amount);
}

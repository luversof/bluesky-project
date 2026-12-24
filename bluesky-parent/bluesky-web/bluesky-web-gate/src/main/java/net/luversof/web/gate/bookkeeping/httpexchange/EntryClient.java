package net.luversof.web.gate.bookkeeping.httpexchange;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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

/** api-bookkeeping 내역. */
@HttpExchange(url = "/api/books/{bookId}/entries", contentType = MediaType.APPLICATION_JSON_VALUE)
public interface EntryClient {

  record Entry(
      UUID id,
      UUID bookId,
      EntryType type,
      LocalDate entryDate,
      LocalTime entryTime,
      BigDecimal amount,
      BigDecimal toAmount,
      UUID assetId,
      UUID toAssetId,
      UUID categoryId,
      String content,
      String memo,
      Integer installmentMonths,
      UUID createdBy,
      Instant createdDate) {}

  /** 같은 통화 이체는 toAmount 를 비워도 된다. installmentMonths 는 신용카드 지출 할부(2~36), null 이면 일시불. */
  record EntryCommand(
      EntryType type,
      LocalDate entryDate,
      LocalTime entryTime,
      BigDecimal amount,
      BigDecimal toAmount,
      UUID assetId,
      UUID toAssetId,
      UUID categoryId,
      String content,
      String memo,
      Integer installmentMonths) {}

  /**
   * 검색(기간 양 끝 포함), 최근 날짜 먼저. 분류끼리 · 자산끼리는 "또는".
   *
   * @param from yyyy-MM-dd(LocalDate.toString()), null 이면 처음부터. 날짜 형식이 포맷 설정을 타지 않게 문자열로 넘긴다
   * @param to yyyy-MM-dd, null 이면 끝까지
   */
  /** search 가 한 번에 돌려주는 최대 건수(API EntryService.SEARCH_LIMIT). 최근 순이라 넘치면 오래된 쪽이 빠진다. */
  int SEARCH_LIMIT = 2000;

  @GetExchange
  List<Entry> search(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String q,
      @RequestParam(name = "categoryId", required = false) List<UUID> categoryIds,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds);

  /** 검색 자동완성: q(두 글자부터)가 들어간 내용 · 메모, 많이 쓴 순 최대 10개. */
  @GetExchange("/suggestions")
  List<String> suggestions(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestParam String q);

  /** 가장 이른 내역 날짜(내역이 없으면 date 가 null). */
  record FirstDate(LocalDate date) {}

  @GetExchange("/first-date")
  FirstDate firstDate(@PathVariable UUID bookId, @RequestParam UUID userId);

  /** 오늘까지의 내역 중 가장 늦은 날짜(내역이 없으면 date 가 null). */
  record LastDate(LocalDate date) {}

  @GetExchange("/last-date")
  LastDate lastDate(@PathVariable UUID bookId, @RequestParam UUID userId);

  /** 내역을 입력한 마지막 날(오늘까지). 곁가지라 못 불러와도 화면은 뜬다 - 그때와 내역이 없을 때 null. */
  default LocalDate enteredUntil(UUID bookId, UUID userId) {
    try {
      return lastDate(bookId, userId).date();
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(EntryClient.class)
          .warn("bookkeeping last entry date unavailable", e);
      return null;
    }
  }

  /** 가져오기 결과. */
  record ImportResult(int count) {}

  /** 한꺼번에 넣기(최대 2000, 하나라도 틀리면 아무것도 넣지 않는다). */
  @PostExchange("/import")
  ImportResult importAll(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestBody List<EntryCommand> commands);

  record CategoryChange(List<UUID> entryIds, UUID categoryId) {}

  record CategoryChangeResult(int count) {}

  /** 여러 내역의 분류만 한 번에(하나라도 틀리면 아무것도 바꾸지 않는다). */
  @PostExchange("/category")
  CategoryChangeResult changeCategory(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestBody CategoryChange command);

  @PostExchange
  Entry create(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestBody EntryCommand command);

  @PutExchange("/{entryId}")
  Entry update(
      @PathVariable UUID bookId,
      @PathVariable UUID entryId,
      @RequestParam UUID userId,
      @RequestBody EntryCommand command);

  @DeleteExchange("/{entryId}")
  void delete(@PathVariable UUID bookId, @PathVariable UUID entryId, @RequestParam UUID userId);
}

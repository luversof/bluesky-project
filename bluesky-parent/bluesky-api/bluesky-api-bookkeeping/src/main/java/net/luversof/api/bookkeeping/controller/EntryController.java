package net.luversof.api.bookkeeping.controller;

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

import net.luversof.api.bookkeeping.domain.Entry;
import net.luversof.api.bookkeeping.service.EntryCommand;
import net.luversof.api.bookkeeping.service.EntryService;
import net.luversof.api.bookkeeping.service.EntryService.EntrySearch;

/**
 * 가계부 내역
 *
 * <p>검색은 최근 날짜 먼저. 기간을 주지 않으면 전체 기간.
 */
@RestController
@RequestMapping(value = "/api/books/{bookId}/entries", produces = MediaType.APPLICATION_JSON_VALUE)
public class EntryController {

  private final EntryService entryService;

  public EntryController(EntryService entryService) {
    this.entryService = entryService;
  }

  /**
   * 내역 검색
   *
   * <p>기간(양 끝 포함) 안의 내역. 최근 날짜 먼저. 분류 · 자산은 여러 번 줄 수 있다(같은 종류끼리 "또는").
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param from 시작일(선택, 없으면 처음부터)
   * @param to 종료일(선택, 없으면 끝까지)
   * @param q 검색어(선택)
   * @param categoryIds 분류(선택, 여러 개)
   * @param assetIds 자산(선택, 여러 개)
   * @return 내역 목록
   */
  @GetMapping
  public List<Entry> search(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String q,
      @RequestParam(name = "categoryId", required = false) List<UUID> categoryIds,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds) {
    return entryService.search(bookId, userId, new EntrySearch(from, to, q, categoryIds, assetIds));
  }

  /**
   * 검색 자동완성
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param q 입력한 글자(두 글자부터)
   * @return q 가 들어간 내용 · 메모, 많이 쓴 순 최대 10개
   */
  @GetMapping("/suggestions")
  public List<String> suggestions(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestParam String q) {
    return entryService.suggest(bookId, userId, q);
  }

  /** 가장 이른 내역 날짜. 내역이 없으면 date 가 null. */
  public record FirstDate(LocalDate date) {}

  /**
   * 가장 이른 내역 날짜
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @return 가장 이른 날짜(내역이 없으면 null)
   */
  @GetMapping("/first-date")
  public FirstDate firstDate(@PathVariable UUID bookId, @RequestParam UUID userId) {
    return new FirstDate(entryService.firstDate(bookId, userId));
  }

  /** 오늘까지의 내역 중 가장 늦은 날짜. 내역이 없으면 date 가 null. */
  public record LastDate(LocalDate date) {}

  /**
   * 가장 늦은 내역 날짜
   *
   * <p>이체를 포함하고, 앞날로 적은 내역은 뺀다.
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @return 가장 늦은 날짜(내역이 없으면 null)
   */
  @GetMapping("/last-date")
  public LastDate lastDate(@PathVariable UUID bookId, @RequestParam UUID userId) {
    return new LastDate(entryService.lastDate(bookId, userId));
  }

  /**
   * 내역 등록
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자(기록자가 된다)
   * @param command 날짜 · 종류 · 금액 · 자산 · 분류 · 메모
   * @return 넣은 내역
   */
  @PostMapping
  public Entry create(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestBody EntryCommand command) {
    return entryService.create(bookId, userId, command);
  }

  /** 가져오기 결과. */
  public record ImportResult(int count) {}

  /**
   * 내역 일괄 등록
   *
   * <p>최대 2000건. 하나라도 실패하면 아무것도 넣지 않는다.
   */
  @PostMapping("/import")
  public ImportResult importAll(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestBody List<EntryCommand> commands) {
    return new ImportResult(entryService.importAll(bookId, userId, commands));
  }

  /** 분류를 바꿀 내역과 새 분류. */
  public record CategoryChange(List<UUID> entryIds, UUID categoryId) {}

  /** 분류를 바꾼 건수. */
  public record CategoryChangeResult(int count) {}

  /**
   * 내역 분류 일괄 변경
   *
   * <p>최대 2000건. 하나라도 실패하면 아무것도 바꾸지 않는다.
   */
  @PostMapping("/category")
  public CategoryChangeResult changeCategory(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestBody CategoryChange command) {
    return new CategoryChangeResult(
        entryService.changeCategory(bookId, userId, command.entryIds(), command.categoryId()));
  }

  /**
   * 내역 수정
   *
   * <p>기록자와 기록 시각은 처음 값을 유지한다.
   *
   * @param bookId 가계부 id
   * @param entryId 내역 id
   * @param userId 요청한 사용자
   * @param command 바꿀 값
   * @return 고친 내역
   */
  @PutMapping("/{entryId}")
  public Entry update(
      @PathVariable UUID bookId,
      @PathVariable UUID entryId,
      @RequestParam UUID userId,
      @RequestBody EntryCommand command) {
    return entryService.update(bookId, userId, entryId, command);
  }

  /**
   * 내역 삭제
   *
   * @param bookId 가계부 id
   * @param entryId 내역 id
   * @param userId 요청한 사용자
   */
  @DeleteMapping("/{entryId}")
  public void delete(
      @PathVariable UUID bookId, @PathVariable UUID entryId, @RequestParam UUID userId) {
    entryService.delete(bookId, userId, entryId);
  }
}

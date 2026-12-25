package net.luversof.web.gate.bookkeeping.httpexchange;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

import net.luversof.web.gate.bookkeeping.constant.EntryType;

/** api-bookkeeping 편한가계부 백업(.mmbak) 동기화. 파일은 그대로 넘기고 해석은 API 가 한다. */
@HttpExchange(url = "/api/books/{bookId}/import/mmbak")
public interface MmbakClient {

  /** 개수. 자산 · 분류는 deleted 대신 hidden, 내역은 linked · hidden 이 늘 0 이다. */
  record Counts(int created, int linked, int updated, int hidden, int deleted, int unchanged) {

    boolean noChange() {
      return created + linked + updated + hidden + deleted == 0;
    }
  }

  /** monthStartDay: 기준일이 바뀌었을 때만(전 → 후), 아니면 null. */
  record MmbakImportResult(
      boolean dryRun,
      Counts assets,
      Counts categories,
      Counts entries,
      DayChange monthStartDay,
      List<EntryChange> changes,
      java.time.LocalDate sourceLastDate) {

    /** 가계부가 이미 백업과 같다. API 가 저장한 것은 모두 개수에 들어 있다. */
    public boolean noChange() {
      return assets.noChange()
          && categories.noChange()
          && entries.noChange()
          && monthStartDay == null;
    }
  }

  /** 내역 하나의 변화. 추가면 before, 삭제면 after 가 null. 종류마다 최근 것만 온다(전체 개수는 Counts). */
  record EntryChange(EntryLine before, EntryLine after) {}

  record EntryLine(
      EntryType type,
      LocalDate entryDate,
      LocalTime entryTime,
      BigDecimal amount,
      BigDecimal toAmount,
      String asset,
      String toAsset,
      String category,
      String content,
      String memo,
      Integer installmentMonths) {}

  record DayChange(int from, int to) {}

  record SyncStatus(boolean synced) {}

  /** 동기화로 들어온 내역이 있나. */
  @GetExchange
  SyncStatus status(@PathVariable UUID bookId, @RequestParam UUID userId);

  /** 안내용 - 못 불러오면 false(안내만 빠진다). */
  default boolean synced(UUID bookId, UUID userId) {
    try {
      return status(bookId, userId).synced();
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(MmbakClient.class)
          .warn("bookkeeping sync status unavailable", e);
      return false;
    }
  }

  /** 반영한 동기화 한 번. 개수는 내역만 센다. */
  record MmbakSync(
      java.time.Instant createdDate,
      LocalDate sourceLastDate,
      int created,
      int updated,
      int deleted) {}

  @GetExchange("/history")
  List<MmbakSync> history(@PathVariable UUID bookId, @RequestParam UUID userId);

  /** 곁가지 - 못 불러오면 비운다(이력 구역만 빠진다). */
  default List<MmbakSync> historyOrEmpty(UUID bookId, UUID userId) {
    try {
      return history(bookId, userId);
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(MmbakClient.class)
          .warn("bookkeeping sync history unavailable", e);
      return List.of();
    }
  }

  @PostExchange(contentType = MediaType.MULTIPART_FORM_DATA_VALUE)
  MmbakImportResult importMmbak(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestPart("file") MultipartFile file,
      @RequestParam boolean dryRun);
}

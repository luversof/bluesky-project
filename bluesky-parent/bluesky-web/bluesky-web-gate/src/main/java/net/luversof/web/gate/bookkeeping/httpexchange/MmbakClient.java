package net.luversof.web.gate.bookkeeping.httpexchange;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** api-bookkeeping 편한가계부 백업(.mmbak) 동기화. 파일은 그대로 넘기고 해석은 API 가 한다. */
@HttpExchange(url = "/api/books/{bookId}/import/mmbak")
public interface MmbakClient {

  /** 개수. 자산 · 분류는 deleted 대신 hidden, 내역은 linked · hidden 이 늘 0 이다. */
  record Counts(int created, int linked, int updated, int hidden, int deleted, int unchanged) {}

  /** monthStartDay: 기준일이 바뀌었을 때만(전 → 후), 아니면 null. */
  record MmbakImportResult(
      boolean dryRun, Counts assets, Counts categories, Counts entries, DayChange monthStartDay) {}

  record DayChange(int from, int to) {}

  @PostExchange(contentType = MediaType.MULTIPART_FORM_DATA_VALUE)
  MmbakImportResult importMmbak(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestPart("file") MultipartFile file,
      @RequestParam boolean dryRun);
}

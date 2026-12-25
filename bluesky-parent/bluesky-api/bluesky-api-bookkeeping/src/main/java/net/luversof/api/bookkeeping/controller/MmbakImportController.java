package net.luversof.api.bookkeeping.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import net.luversof.api.bookkeeping.service.MmbakImportService;
import net.luversof.api.bookkeeping.service.MmbakImportService.MmbakImportResult;
import net.luversof.api.bookkeeping.service.MmbakImportService.SyncStatus;

/**
 * 편한가계부 백업 가져오기
 *
 * <p>편한가계부 백업(.mmbak) 동기화. 규칙은 docs/design/bookkeeping-mmbak-sync.md.
 */
@RestController
public class MmbakImportController {

  private final MmbakImportService mmbakImportService;

  public MmbakImportController(MmbakImportService mmbakImportService) {
    this.mmbakImportService = mmbakImportService;
  }

  /**
   * 편한가계부 동기화 여부 조회
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @return 동기화로 들어온 내역이 있으면 synced 가 true
   */
  @GetMapping("/api/books/{bookId}/import/mmbak")
  public SyncStatus status(@PathVariable UUID bookId, @RequestParam UUID userId) {
    return mmbakImportService.status(bookId, userId);
  }

  /** 최근 동기화 이력(최근 것부터 10번). 미리보기는 남지 않는다. */
  @GetMapping("/api/books/{bookId}/import/mmbak/history")
  public java.util.List<net.luversof.api.bookkeeping.repository.MmbakSyncQuery.MmbakSync> history(
      @PathVariable UUID bookId, @RequestParam UUID userId) {
    return mmbakImportService.history(bookId, userId);
  }

  /**
   * 편한가계부 백업으로 가계부 갱신
   *
   * <p>OWNER 만. 원본 ID 로 짝지어 가져온 자산 · 분류 · 내역을 원본에 맞춘다. 직접 넣은 행은 그대로 둔다. 하나라도 틀리면 아무것도 바꾸지 않는다.
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param file 편한가계부 백업 파일(.mmbak)
   * @param dryRun true 면 바뀔 개수만 계산하고 반영하지 않는다
   * @return 자산 · 분류 · 내역별 개수
   */
  @PostMapping(
      value = "/api/books/{bookId}/import/mmbak",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public MmbakImportResult importMmbak(
      @PathVariable UUID bookId,
      @RequestParam UUID userId,
      @RequestPart("file") MultipartFile file,
      @RequestParam(defaultValue = "false") boolean dryRun)
      throws IOException {
    // SQLite 는 파일 경로로만 열 수 있다
    var temp = Files.createTempFile("bookkeeping-", ".mmbak");
    try {
      file.transferTo(temp);
      return mmbakImportService.importFile(bookId, userId, temp, dryRun);
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}

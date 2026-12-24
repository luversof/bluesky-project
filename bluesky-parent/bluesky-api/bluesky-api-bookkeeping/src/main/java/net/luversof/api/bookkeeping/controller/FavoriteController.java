package net.luversof.api.bookkeeping.controller;

import java.util.List;
import java.util.UUID;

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

import net.luversof.api.bookkeeping.domain.BookFavorite;
import net.luversof.api.bookkeeping.service.FavoriteService;
import net.luversof.api.bookkeeping.service.FavoriteService.FavoriteCommand;

/**
 * 가계부 즐겨찾기
 *
 * <p>자주 쓰는 내역 틀.
 */
@RestController
@RequestMapping(
    value = "/api/books/{bookId}/favorites",
    produces = MediaType.APPLICATION_JSON_VALUE)
public class FavoriteController {

  private final FavoriteService favoriteService;

  public FavoriteController(FavoriteService favoriteService) {
    this.favoriteService = favoriteService;
  }

  /**
   * 즐겨찾기 목록 조회
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @return 즐겨찾기 목록
   */
  @GetMapping
  public List<BookFavorite> list(@PathVariable UUID bookId, @RequestParam UUID userId) {
    return favoriteService.list(bookId, userId);
  }

  /**
   * 즐겨찾기 생성
   *
   * @param bookId 가계부 id
   * @param userId 요청한 사용자
   * @param command 내역 틀(종류 · 금액 · 자산 · 분류 · 메모)
   * @return 만든 즐겨찾기
   */
  @PostMapping
  public BookFavorite create(
      @PathVariable UUID bookId, @RequestParam UUID userId, @RequestBody FavoriteCommand command) {
    return favoriteService.create(bookId, userId, command);
  }

  /**
   * 즐겨찾기 수정
   *
   * <p>종류는 바꾸지 않는다(보내도 무시한다).
   *
   * @param bookId 가계부 id
   * @param favoriteId 즐겨찾기 id
   * @param userId 요청한 사용자
   * @param command 바꿀 값
   * @return 바꾼 즐겨찾기
   */
  @PutMapping("/{favoriteId}")
  public BookFavorite update(
      @PathVariable UUID bookId,
      @PathVariable UUID favoriteId,
      @RequestParam UUID userId,
      @RequestBody FavoriteCommand command) {
    return favoriteService.update(bookId, userId, favoriteId, command);
  }

  /**
   * 즐겨찾기 삭제
   *
   * @param bookId 가계부 id
   * @param favoriteId 즐겨찾기 id
   * @param userId 요청한 사용자
   */
  @DeleteMapping("/{favoriteId}")
  public void delete(
      @PathVariable UUID bookId, @PathVariable UUID favoriteId, @RequestParam UUID userId) {
    favoriteService.delete(bookId, userId, favoriteId);
  }
}

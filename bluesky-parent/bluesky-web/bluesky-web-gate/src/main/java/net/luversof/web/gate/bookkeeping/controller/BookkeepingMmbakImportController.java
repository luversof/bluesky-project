package net.luversof.web.gate.bookkeeping.controller;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import io.github.luversof.boot.exception.BlueskyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.MmbakImportResult;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 편한가계부 백업(.mmbak) 동기화 화면. 규칙은 docs/design/bookkeeping-mmbak-sync.md.
 *
 * <p>한 폼에서 미리보기(dryRun)와 반영을 htmx 로 보내고 결과 조각만 바꾼다. 파일 입력이 선택된 채 남으므로 서버는 파일을 보관하지 않는다. 결과 조각은 오류도
 * 200 으로 낸다 - htmx 는 4xx 응답을 바꿔 넣지 않는다.
 */
@Controller
@RequestMapping(value = "/bookkeeping/{bookId}/import/mmbak", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingMmbakImportController {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingMmbakImportController.class);

  /** 결과 조각. result · error 중 하나만 있다. */
  public record MmbakResult(UUID bookId, MmbakImportResult result, String error) {}

  private final BookClient bookClient;
  private final MmbakClient mmbakClient;
  private final EntryClient entryClient;

  public BookkeepingMmbakImportController(
      BookClient bookClient, MmbakClient mmbakClient, EntryClient entryClient) {
    this.bookClient = bookClient;
    this.mmbakClient = mmbakClient;
    this.entryClient = entryClient;
  }

  @GetMapping
  public String form(
      @PathVariable UUID bookId,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    try {
      var userId = UserUtil.requireUserId();
      model.addAttribute("book", bookClient.get(bookId, userId));
      model.addAttribute("lastDate", entryClient.enteredUntil(bookId, userId));
      model.addAttribute("history", mmbakClient.historyOrEmpty(bookId, userId));
    } catch (BlueskyException e) {
      return BookkeepingViewController.forbidden(e, response, model);
    }
    return "bookkeeping/mmbak";
  }

  /** 반영 뒤 열 달: 마지막 내역이 든 달. 새 달이 막 열린 날에는 이번 달이 비어 있다. 못 불러오면 null(이번 달). */
  private String lastMonth(UUID bookId, UUID userId) {
    var last = entryClient.enteredUntil(bookId, userId);
    if (last == null) {
      return null;
    }
    try {
      return Period.monthOf(last, bookClient.get(bookId, userId).monthStartDay()).toString();
    } catch (RuntimeException e) {
      log.warn("bookkeeping book unavailable", e);
      return null;
    }
  }

  @PostMapping
  public String submit(
      @PathVariable UUID bookId,
      @RequestParam(required = false) MultipartFile file,
      @RequestParam(defaultValue = "true") boolean dryRun,
      Model model) {
    var userId = UserUtil.requireUserId();
    MmbakResult result;
    if (file == null || file.isEmpty()) {
      result = new MmbakResult(bookId, null, BookkeepingView.msg("bookkeeping.mmbak.error.noFile"));
    } else {
      try {
        result =
            new MmbakResult(bookId, mmbakClient.importMmbak(bookId, userId, file, dryRun), null);
      } catch (BlueskyException e) {
        if (e.getStatus() >= 500) {
          throw e;
        }
        result =
            new MmbakResult(
                bookId,
                null,
                StockViewSupport.failureMessage(
                    e, BookkeepingView.msg("bookkeeping.error.action")));
      }
    }
    model.addAttribute("result", result);
    if (result.result() != null) {
      // 미리보기는 되돌려지므로 지금 가계부의 마지막 날, 반영이면 반영한 뒤의 마지막 날이다
      model.addAttribute("lastDate", entryClient.enteredUntil(bookId, userId));
      if (!dryRun) {
        model.addAttribute("month", lastMonth(bookId, userId));
        model.addAttribute("history", mmbakClient.historyOrEmpty(bookId, userId));
      }
    }
    return "bookkeeping/fragments/mmbakResult";
  }
}

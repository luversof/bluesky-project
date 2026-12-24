package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.exception.BlueskyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.AssetMonthBalance;
import net.luversof.web.gate.bookkeeping.support.AssetGroups;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.CardBillView;
import net.luversof.web.gate.bookkeeping.support.NetWorthView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 자산 화면: 순자산 · 자산 · 부채(기준통화 환산)와 최근 12개월 순자산 추이, 종류별 자산 · 잔액, 카드는 결제 예정액(이번 달 · 다음 달, 달력 월 기준). 자산을
 * 누르면 내역 화면의 자산 필터로 그 자산의 내역을 본다. 자산 추가 · 수정도 여기서 한다.
 *
 * <p>쓰기는 성공하면 자산 화면으로 돌려보내고(PRG), 실패하면 그 자리에서 오류와 함께 다시 그린다.
 */
@Controller
@RequestMapping(value = "/bookkeeping/{bookId}/assets", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingAssetViewController {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingAssetViewController.class);

  /** 이번 달 끝 순자산 요약(기준통화 환산). 시간에 따른 변화는 통계의 자산 현황이 맡는다. */
  public record Worth(NetWorthView.Result result, String base) {}

  @FunctionalInterface
  interface Action {
    void run(UUID userId);
  }

  private final BookClient bookClient;
  private final AssetClient assetClient;
  private final BookkeepingStatsLoader statsLoader;
  private final MmbakClient mmbakClient;

  public BookkeepingAssetViewController(
      BookClient bookClient,
      AssetClient assetClient,
      BookkeepingStatsLoader statsLoader,
      MmbakClient mmbakClient) {
    this.bookClient = bookClient;
    this.assetClient = assetClient;
    this.statsLoader = statsLoader;
    this.mmbakClient = mmbakClient;
  }

  @GetMapping
  public String assets(
      @PathVariable UUID bookId,
      @RequestParam(required = false) UUID editAsset,
      @RequestParam(required = false) String manage,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    return view(bookId, UserUtil.requireUserId(), editAsset, manage != null, response, model);
  }

  @PostMapping
  public String addAsset(
      @PathVariable UUID bookId,
      @RequestParam AssetKind kind,
      @RequestParam String name,
      @RequestParam String currency,
      @RequestParam(required = false) String openingBalance,
      @RequestParam(required = false) Integer paymentDay,
      @RequestParam(required = false) UUID linkedAssetId,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        null,
        userId ->
            assetClient.create(
                bookId,
                userId,
                new AssetCommand(
                    kind,
                    name,
                    currency,
                    BookkeepingViewController.number(openingBalance),
                    paymentDay,
                    linkedAssetId,
                    null)),
        null,
        response,
        model);
  }

  @PostMapping("/{assetId}")
  public String updateAsset(
      @PathVariable UUID bookId,
      @PathVariable UUID assetId,
      @RequestParam AssetKind kind,
      @RequestParam String name,
      @RequestParam String currency,
      @RequestParam(required = false) String openingBalance,
      @RequestParam(required = false) Integer paymentDay,
      @RequestParam(required = false) UUID linkedAssetId,
      @RequestParam(required = false) String hidden,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        assetId,
        userId ->
            assetClient.update(
                bookId,
                assetId,
                userId,
                new AssetCommand(
                    kind,
                    name,
                    currency,
                    BookkeepingViewController.number(openingBalance),
                    paymentDay,
                    linkedAssetId,
                    hidden != null)),
        assetId,
        response,
        model);
  }

  @PostMapping("/{assetId}/delete")
  public String deleteAsset(
      @PathVariable UUID bookId,
      @PathVariable UUID assetId,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId, null, userId -> assetClient.delete(bookId, assetId, userId), null, response, model);
  }

  @PostMapping("/{assetId}/move")
  public String moveAsset(
      @PathVariable UUID bookId,
      @PathVariable UUID assetId,
      @RequestParam String direction,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        null,
        userId -> assetClient.move(bookId, assetId, userId, direction),
        assetId,
        response,
        model);
  }

  /** 성공하면 자산 관리를 연 채 row(손댄 자산)의 줄로, 없으면 관리 구역 머리로 돌아간다. 실패하면 editing(고치던 자산)의 폼을 열어 둔다. */
  private String act(
      UUID bookId,
      UUID editing,
      Action action,
      UUID row,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    try {
      action.run(userId);
      return "redirect:/bookkeeping/"
          + bookId
          + "/assets?manage=1#"
          + (row == null ? "bk-asset-manage" : "bk-row-" + row);
    } catch (NumberFormatException e) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      model.addAttribute(
          BookkeepingViewController.ERROR, BookkeepingView.msg("bookkeeping.error.input"));
    } catch (BlueskyException e) {
      BookkeepingViewController.failed(e, response, model);
    }
    return view(bookId, userId, editing, true, response, model);
  }

  private String view(
      UUID bookId,
      UUID userId,
      UUID editAsset,
      boolean manage,
      HttpServletResponse response,
      Model model) {
    Book book;
    try {
      book = bookClient.get(bookId, userId);
    } catch (BlueskyException e) {
      return BookkeepingViewController.forbidden(e, response, model);
    }
    model.addAttribute("book", book);
    var assets = assetClient.list(bookId, userId);
    var end = Period.currentMonth(book.monthStartDay());
    var balances = balances(bookId, userId, end);
    model.addAttribute("monthEnds", monthEnds(balances));
    model.addAttribute("worth", worth(bookId, userId, book, assets, balances, end));
    model.addAttribute("page", AssetGroups.of(assets));
    model.addAttribute("assets", assets);
    model.addAttribute("editAsset", editAsset);
    model.addAttribute("synced", editAsset != null && mmbakClient.synced(bookId, userId));
    model.addAttribute("manage", manage);
    model.addAttribute("currencies", BookkeepingView.CURRENCIES);
    if (assets.stream().anyMatch(a -> a.asset().kind() == AssetKind.CREDIT_CARD)) {
      model.addAttribute("cardBills", cardBills(bookId, userId));
    }
    return "bookkeeping/assets";
  }

  /** 지난달 끝과 이번 달 끝 잔액. 곁가지 - 못 불러오면 null(순자산 요약 없이 그린다). */
  private List<AssetMonthBalance> balances(UUID bookId, UUID userId, YearMonth end) {
    try {
      return statsLoader.balances(bookId, userId, end.minusMonths(1), end);
    } catch (RuntimeException e) {
      log.warn("bookkeeping asset balances unavailable", e);
      return null;
    }
  }

  /** 자산별 [지난달 끝, 이번 달 끝] 잔액 - 체크카드 이번 달 사용액(AssetGroups.monthUsage)에 쓴다. */
  static Map<UUID, List<BigDecimal>> monthEnds(List<AssetMonthBalance> balances) {
    if (balances == null) {
      return Map.of();
    }
    var result = new LinkedHashMap<UUID, List<BigDecimal>>();
    balances.forEach(
        b -> result.computeIfAbsent(b.assetId(), k -> new ArrayList<>()).add(b.balance()));
    return result;
  }

  private Worth worth(
      UUID bookId,
      UUID userId,
      Book book,
      List<AssetBalance> assets,
      List<AssetMonthBalance> balances,
      YearMonth end) {
    if (balances == null || assets.isEmpty()) {
      return null;
    }
    var period = new Period(Period.CUSTOM, end, end, Period.Unit.MONTH);
    var result =
        NetWorthView.of(
            balances,
            assets.stream().map(AssetBalance::asset).toList(),
            book.baseCurrency(),
            statsLoader.rates(bookId, userId, end.minusMonths(1), end),
            period);
    return new Worth(result, book.baseCurrency());
  }

  /** 곁가지 - 못 불러오면 안내만. 결제 달은 오늘이 속한 달과 다음 달. */
  private CardBillView cardBills(UUID bookId, UUID userId) {
    var month = YearMonth.now();
    try {
      return CardBillView.of(
          assetClient.cardBills(bookId, userId, month.toString()),
          assetClient.cardBills(bookId, userId, month.plusMonths(1).toString()));
    } catch (RuntimeException e) {
      log.warn("bookkeeping card bills unavailable", e);
      return CardBillView.unavailable();
    }
  }
}

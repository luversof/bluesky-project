package net.luversof.web.gate.stock.controller;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.BiFunction;

import org.springframework.context.MessageSource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.security.access.prepost.BlueskyPreAuthorize;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.stock.httpexchange.AccountClient;
import net.luversof.web.gate.stock.httpexchange.DividendClient;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.StockItemClient;
import net.luversof.web.gate.stock.httpexchange.TradeClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;
import net.luversof.web.gate.stock.service.EtfCheckSupport;

/** 종목 상세와 대시보드에 붙는 점검. 지수 비교 계산을 기다리느라 화면이 늦지 않게 따로 받는다. */
@Controller
@RequestMapping(value = "/stock/htmx", produces = MediaType.TEXT_HTML_VALUE)
public class StockItemCheckHtmxController extends StockBaseHtmxController {

  private static final org.slf4j.Logger log =
      org.slf4j.LoggerFactory.getLogger(StockItemCheckHtmxController.class);

  private final IndexComparisonClient indexComparisonClient;

  private final ExecutorService stockRemoteCallExecutor;

  public StockItemCheckHtmxController(
      TradeProfitClient tradeProfitClient,
      TradeClient tradeClient,
      AccountClient accountClient,
      StockItemClient stockItemClient,
      DividendClient dividendClient,
      IndexComparisonClient indexComparisonClient,
      ExecutorService stockRemoteCallExecutor,
      MessageSource messageSource) {
    super(
        tradeProfitClient,
        tradeClient,
        accountClient,
        stockItemClient,
        dividendClient,
        messageSource);
    this.indexComparisonClient = indexComparisonClient;
    this.stockRemoteCallExecutor = stockRemoteCallExecutor;
  }

  @BlueskyPreAuthorize
  @GetMapping("/item-check")
  public String itemCheck(@RequestParam UUID stockItemId, Model model) {
    var userId = UserUtil.getUserId();
    if (userId == null) {
      return loginRequiredView(model);
    }
    try {
      model.addAttribute(
          "check",
          compared(
              userId, (comparison, stocks) -> EtfCheckSupport.of(comparison, stocks, stockItemId)));
    } catch (RuntimeException e) {
      log.warn("item check load failed", e);
      model.addAttribute("loadError", true);
    }
    return "stock/htmx/itemCheck";
  }

  /** 대시보드의 요약. */
  @BlueskyPreAuthorize
  @GetMapping("/holdings-check")
  public String holdingsCheck(Model model) {
    var userId = UserUtil.getUserId();
    if (userId == null) {
      return loginRequiredView(model);
    }
    try {
      model.addAttribute("checks", compared(userId, EtfCheckSupport::check));
    } catch (RuntimeException e) {
      log.warn("holdings check load failed", e);
      model.addAttribute("loadError", true);
    }
    return "stock/htmx/holdingsCheck";
  }

  private <T> T compared(UUID userId, BiFunction<Comparison, List<Item>, T> check) {
    var stocks =
        CompletableFuture.supplyAsync(
            () -> indexComparisonClient.stocks(userId, true), stockRemoteCallExecutor);
    var comparison = indexComparisonClient.compare(userId, true);
    return check.apply(comparison, stocks.join());
  }
}

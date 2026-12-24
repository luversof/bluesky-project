package net.luversof.web.gate.stock.controller;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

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
import net.luversof.web.gate.stock.httpexchange.StockItemClient;
import net.luversof.web.gate.stock.httpexchange.TradeClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;
import net.luversof.web.gate.stock.service.EtfCheckSupport;

/** 종목 상세에 붙는 한 줄 점검. 지수 비교 계산을 기다리느라 종목 상세가 늦지 않게 따로 받는다. */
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
      var stocks =
          CompletableFuture.supplyAsync(
              () -> indexComparisonClient.stocks(userId), stockRemoteCallExecutor);
      var comparison = indexComparisonClient.compare(userId, true);
      model.addAttribute(
          "check",
          EtfCheckSupport.check(comparison, stocks.join()).stream()
              .filter(check -> stockItemId.equals(check.item().stockItemId()))
              .findFirst()
              .orElse(null));
    } catch (RuntimeException e) {
      log.warn("item check load failed", e);
      model.addAttribute("loadError", true);
    }
    return "stock/htmx/itemCheck";
  }
}

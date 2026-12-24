package net.luversof.web.gate.stock.controller;

import org.springframework.context.MessageSource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import io.github.luversof.boot.security.access.prepost.BlueskyPreAuthorize;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.stock.httpexchange.AccountClient;
import net.luversof.web.gate.stock.httpexchange.DividendClient;
import net.luversof.web.gate.stock.httpexchange.StockAnalysisClient;
import net.luversof.web.gate.stock.httpexchange.StockItemClient;
import net.luversof.web.gate.stock.httpexchange.TradeClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;

/** 시황 분석 화면의 시장 상황 표. KIS 를 차례로 불러 몇 초 걸릴 수 있어 화면 본문과 따로 받는다. */
@Controller
@RequestMapping(value = "/stock/htmx", produces = MediaType.TEXT_HTML_VALUE)
public class StockAnalysisHtmxController extends StockBaseHtmxController {

  private static final org.slf4j.Logger log =
      org.slf4j.LoggerFactory.getLogger(StockAnalysisHtmxController.class);

  private final StockAnalysisClient stockAnalysisClient;

  public StockAnalysisHtmxController(
      TradeProfitClient tradeProfitClient,
      TradeClient tradeClient,
      AccountClient accountClient,
      StockItemClient stockItemClient,
      DividendClient dividendClient,
      StockAnalysisClient stockAnalysisClient,
      MessageSource messageSource) {
    super(
        tradeProfitClient,
        tradeClient,
        accountClient,
        stockItemClient,
        dividendClient,
        messageSource);
    this.stockAnalysisClient = stockAnalysisClient;
  }

  @BlueskyPreAuthorize
  @GetMapping("/analysis/market")
  public String market(Model model) {
    var userId = UserUtil.getUserId();
    if (userId == null) {
      return loginRequiredView(model);
    }
    try {
      model.addAttribute("market", stockAnalysisClient.market(userId));
      return "stock/htmx/analysisMarket";
    } catch (RuntimeException e) {
      log.warn("market context load failed", e);
      return ERROR_VIEW;
    }
  }
}

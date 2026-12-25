package net.luversof.web.gate.stock.controller;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.security.access.prepost.BlueskyPreAuthorize;
import jakarta.servlet.http.HttpServletRequest;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.service.EtfCheckSupport;
import net.luversof.web.gate.stock.service.IndexComparisonViewSupport;
import net.luversof.web.gate.stock.support.StockViewSupport;
import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil;
import tools.jackson.databind.json.JsonMapper;

/** 지수 비교: 보유 커버드콜 · 리츠 ETF 가 KOSPI200 보다 나았는지(사용자 요청 2026-12-21). */
@Controller
@RequestMapping(value = "/stock", produces = MediaType.TEXT_HTML_VALUE)
public class StockIndexComparisonViewController {

  private static final Logger log =
      LoggerFactory.getLogger(StockIndexComparisonViewController.class);

  @Autowired private IndexComparisonClient indexComparisonClient;

  @Autowired private IndexComparisonViewSupport indexComparisonViewSupport;

  @Autowired private JsonMapper jsonMapper;

  @Autowired private ExecutorService stockRemoteCallExecutor;

  @BlueskyPreAuthorize
  @GetMapping("/index-comparison")
  public String indexComparison(
      @RequestParam(required = false) String dividends, HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    model.addAttribute("jsonMapper", jsonMapper);
    boolean withDividends = !"false".equals(dividends);
    model.addAttribute("dividends", withDividends);
    try {
      UUID userId = UserUtil.getUserId();
      CompletableFuture<Comparison> excludedFuture =
          CompletableFuture.supplyAsync(
              () -> indexComparisonClient.compare(userId, false), stockRemoteCallExecutor);
      CompletableFuture<List<Item>> includedStocksFuture = stocksFuture(userId, true);
      CompletableFuture<List<Item>> excludedStocksFuture = stocksFuture(userId, false);
      Comparison included = indexComparisonClient.compare(userId, true);
      Comparison excluded = excludedFuture.join();
      List<Item> includedStocks = includedStocksFuture.join();
      List<Item> excludedStocks = excludedStocksFuture.join();
      List<Item> includedItems = IndexComparisonViewSupport.moneyItems(included, includedStocks);
      List<Item> excludedItems = IndexComparisonViewSupport.moneyItems(excluded, excludedStocks);
      List<Item> moneyItems = withDividends ? includedItems : excludedItems;
      Comparison comparison =
          IndexComparisonViewSupport.withStocks(
              withDividends ? included : excluded, withDividends ? includedStocks : excludedStocks);
      model.addAttribute("comparison", comparison);
      model.addAttribute("otherComparison", withDividends ? excluded : included);
      model.addAttribute("moneyItems", moneyItems);
      model.addAttribute(
          "effect",
          indexComparisonViewSupport.dividendEffect(
              included, excluded, includedItems, excludedItems));
      model.addAttribute(
          "excludedSince", IndexComparisonViewSupport.excludedSince(included, excluded));
      if (comparison != null && comparison.asOf() != null) {
        String indexLabel = StockViewSupport.msg("stock.indexComparison.index");
        model.addAttribute("groups", indexComparisonViewSupport.groups(moneyItems));
        model.addAttribute("years", indexComparisonViewSupport.years(comparison));
        model.addAttribute(
            "trend",
            indexComparisonViewSupport.trendChart(
                comparison,
                indexLabel,
                (kind, count) ->
                    IndexComparisonViewSupport.KIND_STOCK.equals(kind)
                        ? StockViewSupport.msg("stock.indexComparison.trend.stocks", count)
                        : StockViewSupport.msg(
                            "stock.indexComparison.trend.market",
                            StockIndexComparisonLabelUtil.kind(kind),
                            count)));
      }
    } catch (RuntimeException e) {
      log.warn("index comparison load failed", e);
      model.addAttribute("loadError", true);
    }
    return "stock/indexComparison";
  }

  /** 내 주식 점검 탭(2026-12-23, 2026-12-24 부터 개별 주식도). 셈의 재료는 옆 탭과 같다 - 두 화면의 수익률이 어긋날 수 없다. */
  @BlueskyPreAuthorize
  @GetMapping("/index-comparison/check")
  public String etfCheckPage(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    try {
      UUID userId = UserUtil.getUserId();
      CompletableFuture<List<Item>> stocksFuture = stocksFuture(userId, true);
      Comparison comparison = indexComparisonClient.compare(userId, true);
      model.addAttribute("comparison", comparison);
      List<Item> stocks = stocksFuture.join();
      model.addAttribute("checks", EtfCheckSupport.check(comparison, stocks));
      model.addAttribute("leaders", EtfCheckSupport.leaders(comparison, stocks));
    } catch (RuntimeException ex) {
      log.warn("etf check load failed", ex);
      model.addAttribute("loadError", true);
    }
    return "stock/etfCheck";
  }

  private CompletableFuture<List<Item>> stocksFuture(UUID userId, boolean dividends) {
    return CompletableFuture.supplyAsync(
        () -> indexComparisonClient.stocks(userId, dividends), stockRemoteCallExecutor);
  }
}

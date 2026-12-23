package net.luversof.web.gate.stock.controller;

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
      Comparison included = indexComparisonClient.compare(userId, true);
      Comparison excluded = excludedFuture.join();
      Comparison comparison = withDividends ? included : excluded;
      model.addAttribute("comparison", comparison);
      model.addAttribute("otherComparison", withDividends ? excluded : included);
      model.addAttribute("effect", indexComparisonViewSupport.dividendEffect(included, excluded));
      model.addAttribute(
          "excludedSince", IndexComparisonViewSupport.excludedSince(included, excluded));
      if (comparison != null && comparison.asOf() != null) {
        String indexLabel = StockViewSupport.msg("stock.indexComparison.index");
        model.addAttribute("groups", indexComparisonViewSupport.groups(comparison));
        model.addAttribute("years", indexComparisonViewSupport.years(comparison));
        model.addAttribute(
            "trend",
            indexComparisonViewSupport.trendChart(
                comparison,
                indexLabel,
                (kind, count) ->
                    StockViewSupport.msg(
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
}

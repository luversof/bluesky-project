package net.luversof.web.gate.stock.controller;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.security.access.prepost.BlueskyPreAuthorize;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.common.menu.domain.Pagination;
import net.luversof.web.gate.stock.constant.TradeType;
import net.luversof.web.gate.stock.domain.Account;
import net.luversof.web.gate.stock.domain.StockItem;
import net.luversof.web.gate.stock.domain.TradeProfit;
import net.luversof.web.gate.stock.dto.request.DividendRequest;
import net.luversof.web.gate.stock.dto.request.TradeProfitRequest;
import net.luversof.web.gate.stock.dto.request.TradeProfitRequestGroup;
import net.luversof.web.gate.stock.dto.request.TradeSearchRequest;
import net.luversof.web.gate.stock.dto.response.HoldingsSnapshotItem;
import net.luversof.web.gate.stock.dto.response.TradeProfitPeriodSummary;
import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesPoint;
import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesResult;
import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesSummary;
import net.luversof.web.gate.stock.dto.response.TradeResponse;
import net.luversof.web.gate.stock.httpexchange.AccountClient;
import net.luversof.web.gate.stock.httpexchange.DataFirstDateClient;
import net.luversof.web.gate.stock.httpexchange.DividendClient;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient;
import net.luversof.web.gate.stock.httpexchange.StockItemClient;
import net.luversof.web.gate.stock.httpexchange.TradeClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;
import net.luversof.web.gate.stock.httpexchange.YearlyCostClient;
import net.luversof.web.gate.stock.support.StockAsyncSupport;
import net.luversof.web.gate.stock.support.StockDateParamException;
import net.luversof.web.gate.stock.util.StockBreakdownNoteUtil;
import net.luversof.web.gate.stock.util.StockContributionUtil;
import net.luversof.web.gate.stock.util.StockCoreHoldingUtil;
import net.luversof.web.gate.stock.util.StockMarketReturnUtil;
import net.luversof.web.gate.stock.util.StockPageNumberUtil;
import net.luversof.web.gate.stock.util.StockPageSizeUtil;
import net.luversof.web.gate.stock.util.StockPriceBasisUtil;
import net.luversof.web.gate.stock.util.StockZoneUtil;
import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil;

@Controller
@RequestMapping(value = "/stock/htmx", produces = MediaType.TEXT_HTML_VALUE)
public class StockAssetGrowthHtmxController extends StockBaseHtmxController {
  private final DataFirstDateClient dataFirstDateClient;

  private final ExecutorService stockRemoteCallExecutor;

  private final YearlyCostClient yearlyCostClient;

  private final IndexComparisonClient indexComparisonClient;

  public StockAssetGrowthHtmxController(
      TradeProfitClient tradeProfitClient,
      TradeClient tradeClient,
      AccountClient accountClient,
      StockItemClient stockItemClient,
      DividendClient dividendClient,
      DataFirstDateClient dataFirstDateClient,
      YearlyCostClient yearlyCostClient,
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
    this.dataFirstDateClient = dataFirstDateClient;
    this.yearlyCostClient = yearlyCostClient;
    this.indexComparisonClient = indexComparisonClient;
    this.stockRemoteCallExecutor = stockRemoteCallExecutor;
  }

  @BlueskyPreAuthorize
  @GetMapping("/asset-growth/view")
  public String assetGrowthView(
      TradeProfitRequest request,
      @RequestParam(required = false) List<String> stockTagList,
      @RequestParam(required = false) String rangeMode,
      @RequestParam(required = false) List<String> excludeCore,
      Model model) {
    var userId = UserUtil.getUserId();
    if (userId == null) {
      return loginRequiredView(model);
    }

    request.setUserId(userId);
    // 역순 기간은 앞뒤를 바로잡는다(피커와 같은 규칙). 그대로 두면 빈 차트가 '데이터 없음' 으로 읽힌다.
    Instant[] orderedRange =
        effectiveRange(rangeMode, request.getStartDate(), request.getEndDate());
    request.setStartDate(orderedRange[0]);
    request.setEndDate(orderedRange[1]);
    // 핵심 보유 제외 토글. 실측 2026-09-08: 한 종목이 평가액의 83.9% 라 이 화면의 차트·기간 손익이 사실상 그 종목
    // 주가였다. 빼고 보면 배당 ETF 들의 성적이 드러난다. 무엇이 핵심인지는 종목의 '핵심' 태그가 정한다.
    // 값은 폼의 hidden 과 누른 버튼 둘에서 함께 올 수 있다.
    boolean excludeCoreRequested = resolveExcludeCore(excludeCore);
    String effectiveRangeMode = rangeMode;

    // 기간 판정과 기본값은 원격 조회에 의존하지 않는다. 먼저 확정해 두면 아래 조회들을
    // 한꺼번에 던질 수 있다(예전에는 종목목록 -> 계좌목록 -> 시계열 -> 최초일자 -> 기간손익 순으로
    // 왕복이 줄줄이 이어져, 백엔드 처리 67.6ms 인 화면이 109.1ms 걸렸다).
    boolean clientProvidedRange =
        !((request.getStartDate() == null || request.getStartDate().toEpochMilli() == 0)
            && (request.getEndDate() == null || request.getEndDate().toEpochMilli() == 0)
            && (rangeMode == null || rangeMode.isBlank()));

    // If no date range provided, default to this year (ytd).
    // 단, '전체(all)'는 빈 기간으로 전체 데이터를 의미하므로 YTD 기본값을 적용하지 않는다.
    if (request.getStartDate() == null
        && request.getEndDate() == null
        && !"all".equalsIgnoreCase(rangeMode)) {
      ZoneId zone = resolveZoneIdOrDefault(request.getTimeZone());
      var preset = resolvePresetRange(rangeMode, zone);
      request.setStartDate(preset.start());
      request.setEndDate(preset.end());
      // 실효 모드를 그대로 쓴다 - 예전에는 '비어 있을 때만' 채워, 모르는 값이 오면 그 값이 살아남았다.
      // 그러면 데이터는 올해로 떨어지는데 '올해' 버튼은 눌리지 않는다 - 실측 2026-09-13
      // rangeMode=oops: 이 화면만 눌린 프리셋이 없고 기간은 2026-01-01~2026-09-13(올해)이었다.
      // 형제 컨트롤러(매매 · 배당 · 활동)는 이미 조건 없이 preset.mode() 를 쓴다.
      effectiveRangeMode = preset.mode();
    }

    // 1단계: 서로 의존이 없는 조회를 동시에 던진다.
    var stockItemsFuture =
        CompletableFuture.supplyAsync(
            () -> emptyIfNull(stockItemClient.getStockItems()), stockRemoteCallExecutor);
    var accountsFuture =
        CompletableFuture.supplyAsync(
            () -> emptyIfNull(accountClient.getAccountsByUserId(userId)), stockRemoteCallExecutor);
    var dataFirstDateFuture =
        CompletableFuture.supplyAsync(
            () -> dataFirstDateClient.findDataFirstDate(userId), stockRemoteCallExecutor);
    var marketIndexFuture =
        CompletableFuture.supplyAsync(
            () -> StockMarketReturnUtil.load(indexComparisonClient), stockRemoteCallExecutor);

    // 계좌 필터가 있으면 보내기 전에 이 사용자 계좌로 좁힌다. 없는 id 가 하나라도 섞이면 api-stock 이
    // 요청을 거절해 이 화면이 통째로 오류가 됐다. 여기 retainAvailableIds 는 지금까지 드롭다운 표시에만
    // 쓰였고 조회 파라미터는 원본 그대로 나갔다. 필터가 없으면 기다리지 않고 그대로 던진다.
    boolean emptyAccountSelection = narrowToOwnedAccounts(request, accountsFuture);
    // 고른 계좌가 하나도 유효하지 않으면 빈 목록이 되는데, 그대로 보내면 파라미터가 아예 빠져
    // '필터 없음'(= 전체)이 되어 오히려 전부 보인다. 목록 화면과 같이 조회를 건너뛴다.

    TradeProfitRequest dateOnlyReqPre = new TradeProfitRequest();
    dateOnlyReqPre.setUserId(userId);
    dateOnlyReqPre.setStartDate(request.getStartDate());
    dateOnlyReqPre.setEndDate(request.getEndDate());
    dateOnlyReqPre.setTimeZone(request.getTimeZone());
    var dateOnlyParams = dateOnlyReqPre.toParams();
    var dateRangeProfitFuture =
        clientProvidedRange
            ? CompletableFuture.supplyAsync(
                () -> emptyIfNull(tradeProfitClient.calculateProfit(dateOnlyParams)),
                stockRemoteCallExecutor)
            : null;

    // 태그가 선택되지 않았다면 종목 id 집합은 종목 목록 조회 결과와 무관하다
    // (resolveStockTagSelection 이 종목 목록을 보는 것은 태그가 있을 때뿐).
    // 그런 경우엔 가장 무거운 시계열 조회(실측 38ms)도 1단계에서 함께 던진다.
    // normalizeStockTags 와 같은 판정: 공백뿐인 값은 태그로 치지 않는다.
    boolean noStockTagSelected =
        stockTagList == null
            || stockTagList.stream().noneMatch(org.springframework.util.StringUtils::hasText);
    // 제외가 걸리면 종목 목록이 와야 '나머지 전부' 를 알 수 있으므로 앞당긴 조회를 쓰지 않는다(태그와 같은 길).
    StockTagSelection earlySelection =
        noStockTagSelected && !excludeCoreRequested
            ? resolveStockTagSelection(null, request.getStockItemIdList(), stockTagList)
            : null;
    CompletableFuture<TradeProfitTimeSeriesResult> earlySeriesFuture = null;
    if (earlySelection != null && !emptyAccountSelection) {
      request.setStockItemIdList(earlySelection.requestedStockItemIds());
      var earlySeriesParams = request.toParams();
      earlySeriesParams.add("granularity", "AUTO");
      earlySeriesParams.add("breakdown", "AUTO");
      earlySeriesFuture =
          CompletableFuture.supplyAsync(
              () -> tradeProfitClient.timeSeriesWithSummary(earlySeriesParams),
              stockRemoteCallExecutor);
    }

    // 매매 이력의 거래 조회는 계좌/종목 필터를 아예 싣지 않고(기간만 본다), 기간도 위에서 이미
    // 확정됐다. 그런데 지금까지는 1단계 응답을 다 받은 뒤에야 출발했다(실측: +6ms). 함께 던진다.
    // 종목 목록은 조회가 끝난 뒤 이름을 붙일 때만 쓰므로 나중에 넘겨도 된다.
    ZoneId tradeHistoryZone = resolveZoneIdOrDefault(request.getTimeZone());
    String tradeHistoryFrom =
        request.getStartDate() != null
            ? request.getStartDate().atZone(tradeHistoryZone).toLocalDate().toString()
            : "";
    String tradeHistoryTo =
        request.getEndDate() != null
            ? request.getEndDate().atZone(tradeHistoryZone).toLocalDate().minusDays(1).toString()
            : "";
    // 태그를 고르지 않았다면 종목 id 집합이 이미 확정돼 있어(earlySelection) 여기서 바로 던질 수 있다.
    // 태그를 골랐다면 종목 목록을 받아야 대상이 정해지므로 아래에서 던진다.
    CompletableFuture<List<TradeResponse>> earlyTradeHistoryFuture = null;
    if (earlySelection != null && !emptyAccountSelection) {
      var earlyTradeHistoryParams =
          tradeHistoryParams(
              userId,
              tradeHistoryFrom,
              tradeHistoryTo,
              request.getAccountIdList(),
              earlySelection.requestedStockItemIds());
      earlyTradeHistoryFuture =
          CompletableFuture.supplyAsync(
              () -> emptyIfNull(tradeClient.findTrades(earlyTradeHistoryParams)),
              stockRemoteCallExecutor);
    }

    // Load filter source lists (full account/stock lists for the detail filter form).
    List<StockItem> stockItemList = StockAsyncSupport.join(stockItemsFuture);
    List<Account> accountList = StockAsyncSupport.join(accountsFuture);

    // 핵심 보유 제외: 명시적 종목 선택이 없을 때만, 종목 목록 전체에서 그 종목만 뺀 집합을 필터로 쓴다.
    Set<UUID> coreStockItemIds = StockCoreHoldingUtil.coreStockItemIds(stockItemList);
    boolean excludedApplied = false;
    if (excludeCoreRequested
        && !coreStockItemIds.isEmpty()
        && (request.getStockItemIdList() == null || request.getStockItemIdList().isEmpty())) {
      excludedApplied = true;
      request.setStockItemIdList(
          stockItemList.stream()
              .map(StockItem::id)
              .filter(id -> id != null && !coreStockItemIds.contains(id))
              .toList());
    }
    // 모든 종목이 핵심이면 제외 뒤에 남는 종목이 없다 - 아래 태그 풀이가 빈 목록을 null(= 필터 없음)로 바꿔 전체가 나왔다(검토 지적 2026-10-29).
    boolean exclusionLeavesNothing = excludedApplied && request.getStockItemIdList().isEmpty();

    // Resolve tag selection -> stock item ids (tags drive the stock selection).
    StockTagSelection stockTagSelection =
        earlySelection != null
            ? earlySelection
            : resolveStockTagSelection(stockItemList, request.getStockItemIdList(), stockTagList);
    List<String> selectedStockTags = stockTagSelection.selectedStockTags();
    request.setStockItemIdList(stockTagSelection.requestedStockItemIds());

    // 필터를 걸었는데 남는 종목이 하나도 없으면(예: 이 사용자가 거래한 적 없는 태그) 종목 목록이 빈
    // 리스트가 된다. 그대로 API 로 보내면 파라미터가 하나도 실리지 않아 '필터 없음'(= 전체)이 된다
    // (실측: 없는 태그로 조회하면 다른 화면은 0 건인데 이 화면만 250 건 전체가 그대로 나왔다).
    // 계좌 쪽과 같은 방식으로 조회를 건너뛴다.
    boolean emptyStockSelection =
        exclusionLeavesNothing
            || (request.getStockItemIdList() != null && request.getStockItemIdList().isEmpty());
    boolean emptySelection = emptyAccountSelection || emptyStockSelection;

    List<UUID> requestedAccountIds = request.getAccountIdList();
    // Exclusion is an implicit filter: keep the dropdown/model selection empty so the form does not
    // carry 80+ ids (measured 2026-09-08: the GET grew to 4.7KB and Tomcat answered 400
    // "Request header is too large"). The hidden excludeStockItemId carries the state instead.
    List<UUID> requestedStockItemIds = excludedApplied ? List.of() : request.getStockItemIdList();

    // 매매 이력 패널은 예전엔 이 응답이 그려진 뒤에야 별도 요청으로 채워졌다(실측: 화면 완료 286ms 중
    // 127ms 가 두 번째 왕복 대기). 같은 기간으로 여기서 함께 계산해 왕복을 없앤다.
    // 시작 시점만 앞당기고 결과는 마지막에 수거하므로 아래 원격 호출들과 겹쳐 돌아간다.
    final var tradeHistoryAccountIds = request.getAccountIdList();
    final var tradeHistoryStockIds = request.getStockItemIdList();
    final var tradeHistoryPreFuture = earlyTradeHistoryFuture;
    var tradeHistoryFuture =
        CompletableFuture.supplyAsync(
            () ->
                emptySelection
                    ? emptyTradeHistory(tradeHistoryFrom, tradeHistoryTo, 20)
                    : buildTradeHistoryData(
                        request.getUserId(),
                        tradeHistoryFrom,
                        tradeHistoryTo,
                        1,
                        20,
                        stockItemList,
                        tradeHistoryAccountIds,
                        tradeHistoryStockIds,
                        tradeHistoryPreFuture,
                        accountsFuture),
            stockRemoteCallExecutor);
    // 페이징 링크가 같은 필터를 유지하도록 질의 문자열을 만들어 넘긴다.
    // 매매 이력 링크 · 차트 점 · 날짜로 여는 보유 스냅숏도 같은 필터로(검토 지적 2026-10-29: 계좌 하나로 좁혀도 전 계좌 · 전 종목 스냅숏이 떴다).
    // 핵심 제외면 종목 id 80 여 개 대신 excludeCore 하나를 싣는다 - 주소가 길어지면 Tomcat 이 400 을 냈다(위 실측). 받는 쪽이 같은 제외를
    // 다시 만든다.
    String filterQuery =
        excludedApplied
            ? tradeHistoryFilterQuery(tradeHistoryAccountIds, null) + "&excludeCore=true"
            : tradeHistoryFilterQuery(tradeHistoryAccountIds, tradeHistoryStockIds);
    model.addAttribute("tradeHistoryFilterQuery", filterQuery);
    model.addAttribute("snapshotFilterQuery", filterQuery);

    // Chart data for the SELECTED range. The upstream aggregateTimeSeries simulates from
    // the first trade (carrying prior holdings) and only outputs from the requested start,
    // so a range query already reflects carried-over holdings at the right granularity
    // (AUTO picks DAILY for short windows). No client-side x-axis windowing needed.
    // 시리즈와 기간 요약을 한 번에 받는다. 예전에는 요약을 별도 프래그먼트가 다시 호출해
    // 같은 시뮬레이션(전체 거래 이력)이 두 번 돌았다.
    // 연도별 세금·비용. 원장 집계라 시뮬레이션과 무관하므로 따로, 그러나 함께 던진다
    // (실측 2026-09-01: 14 행 1.7 KB 100ms. 게이트가 원장을 통째로 받아 더하면 159 KB 다).
    var yearlyCostParams = new org.springframework.util.LinkedMultiValueMap<String, String>();
    yearlyCostParams.add("userId", userId.toString());
    if (request.getStartDate() != null) {
      yearlyCostParams.add("startDate", request.getStartDate().toString());
    }
    if (request.getEndDate() != null) {
      yearlyCostParams.add("endDate", request.getEndDate().toString());
    }
    if (request.getTimeZone() != null && !request.getTimeZone().isBlank()) {
      yearlyCostParams.add("timeZone", request.getTimeZone());
    }
    // 화면의 계좌·종목 필터를 그대로 넘긴다. 2026-09-12 까지 이 표만 안 넘겨서, 한 계좌로 좁혀도
    // 연도별 세금·비용은 전 계좌 합계를 그렸다(실측: 좁히기 전후 표가 바이트 단위로 같았다).
    // 같은 화면의 다른 구역은 모두 이 필터를 따르므로 한 표만 다른 범위를 말하던 셈이다.
    addFilterIds(yearlyCostParams, request);
    var yearlyCostFuture =
        CompletableFuture.supplyAsync(
            () -> yearlyCostClient.findYearlyCost(yearlyCostParams), stockRemoteCallExecutor);

    // 종목별 기여. 이 화면은 기간 손익을 시간(달/해)으로만 쪼갤 수 있었고, 종목으로 쪼갤 곳이
    // 없어 "이 기간에 누가 벌어줬나" 는 답이 없었다. 종목별 표는 두 군데 있었지만 둘 다 반쪽이다 -
    // 자산 현황은 지금 보유한 것만, 매매 화면의 종목별 실현손익은 배당이 빠져 있다.
    //
    // 재료는 셋이다. 기초·기말 보유(한 번에 받는다) · 종목별 실현손익 · 종목별 배당.
    // 종목마다 부르지 않으므로 원격은 3 회만 는다.
    ZoneId contributionZone = resolveZoneIdOrDefault(request.getTimeZone());
    // 기초·기말 날짜는 요약의 규칙(기말 = 배타 endDate 직전 순간)을 따른다. 규칙은 유틸에 있고 거기서 검사한다.
    var contributionDates =
        StockContributionUtil.snapshotDates(
            request.getStartDate(),
            request.getEndDate(),
            contributionZone,
            LocalDate.now(contributionZone));
    LocalDate contributionStart = contributionDates.start();
    LocalDate contributionEnd = contributionDates.end();
    var snapshotParams = new org.springframework.util.LinkedMultiValueMap<String, String>();
    snapshotParams.add("userId", userId.toString());
    if (contributionStart != null) {
      snapshotParams.add("dates", contributionStart.toString());
    }
    snapshotParams.add("dates", contributionEnd.toString());
    snapshotParams.add("timeZone", contributionZone.getId());
    // 화면의 계좌·종목 필터를 그대로 넘긴다. 안 넘기면 평가 변동만 전 계좌를 보게 되어
    // 합계가 위 카드의 기간 손익과 어긋난다.
    addFilterIds(snapshotParams, request);
    var snapshotFuture =
        emptySelection
            ? null
            : CompletableFuture.supplyAsync(
                () -> tradeProfitClient.holdingsSnapshotBatch(snapshotParams),
                stockRemoteCallExecutor);

    // 평가 기준일(마지막 종가 일자)은 "기간을 건 손익" 응답에는 없다 - 실측 2026-09-11:
    // 같은 엔드포인트라도 기간을 주면 currentPrice·evaluationAmount 가 0 이고 currentPriceDate 는 10 행 모두 null 인 반면,
    // 기간 없이 부르면 43 행 전부 날짜가 있고 보유 종목의 마지막 종가가 2026-09-09 다. 그래서 이 화면의 안내 줄이
    // 늘 빠져 있었다(자산 현황·종목 상세·계좌 상세·월배당 탭은 기간 없는 호출을 써서 잘 나온다).
    // 기준일만 쓰는 가벼운 호출을 따로 병렬로 던진다(실측: 28~39ms).
    var priceBasisRequest = new TradeProfitRequest();
    priceBasisRequest.setUserId(userId);
    // 기간은 명시로 떨어낸다 - 실리면 api-stock 이 평가를 계산하지 않는다(HoldingEvaluationRangeGuardTest 의 규칙).
    priceBasisRequest.setStartDate(null);
    priceBasisRequest.setEndDate(null);
    priceBasisRequest.setTimeZone(request.getTimeZone());
    priceBasisRequest.setAccountIdList(request.getAccountIdList());
    priceBasisRequest.setStockItemIdList(request.getStockItemIdList());
    priceBasisRequest.setGroupBy(TradeProfitRequestGroup.STOCKITEM);
    var priceBasisParams = priceBasisRequest.toParams();
    var priceBasisFuture =
        emptySelection
            ? null
            : CompletableFuture.supplyAsync(
                () -> tradeProfitClient.calculateProfit(priceBasisParams), stockRemoteCallExecutor);
    var stockRealizedRequest = new TradeProfitRequest();
    stockRealizedRequest.setUserId(userId);
    stockRealizedRequest.setStartDate(request.getStartDate());
    stockRealizedRequest.setEndDate(request.getEndDate());
    stockRealizedRequest.setTimeZone(request.getTimeZone());
    stockRealizedRequest.setAccountIdList(request.getAccountIdList());
    stockRealizedRequest.setStockItemIdList(request.getStockItemIdList());
    stockRealizedRequest.setGroupBy(TradeProfitRequestGroup.STOCKITEM);
    var stockRealizedParams = stockRealizedRequest.toParams();
    // 기간이 없으면(전체) 위 기준일 요청과 조건이 같다 - 실측 2026-09-23: 같은 calculateProfit?groupBy=STOCKITEM 을 두 번
    // 던졌다(각 18ms).
    // 조건이 같으면 한 번만 던지고 결과를 같이 쓴다(두 쪽 다 읽기만 한다).
    boolean sameAsPriceBasis = stockRealizedParams.equals(priceBasisParams);
    var stockRealizedFuture =
        emptySelection
            ? null
            : sameAsPriceBasis
                ? priceBasisFuture
                : CompletableFuture.supplyAsync(
                    () -> tradeProfitClient.calculateProfit(stockRealizedParams),
                    stockRemoteCallExecutor);

    var contributionDividendParams = request.toParams();
    var contributionDividendFuture =
        emptySelection
            ? null
            : CompletableFuture.supplyAsync(
                () -> dividendClient.findDividendTotalByStockItem(contributionDividendParams),
                stockRemoteCallExecutor);

    TradeProfitTimeSeriesResult timeSeriesResult;
    if (emptySelection) {
      timeSeriesResult = null;
    } else if (earlySeriesFuture != null) {
      timeSeriesResult = StockAsyncSupport.join(earlySeriesFuture);
    } else {
      var seriesParams = request.toParams();
      seriesParams.add("granularity", "AUTO");
      seriesParams.add("breakdown", "AUTO");
      timeSeriesResult = tradeProfitClient.timeSeriesWithSummary(seriesParams);
    }
    List<TradeProfitTimeSeriesPoint> timeSeries =
        timeSeriesResult != null ? timeSeriesResult.series() : null;
    addPeriodSummaryAttributes(model, timeSeriesResult != null ? timeSeriesResult.summary() : null);
    var marketIndex = StockAsyncSupport.join(marketIndexFuture);
    model.addAttribute("marketIndex", marketIndex);
    model.addAttribute(
        "marketReturnPct",
        tradeHistoryFrom.isEmpty() || timeSeriesResult == null
            ? null
            : StockMarketReturnUtil.returnPct(
                marketIndex,
                LocalDate.parse(tradeHistoryFrom),
                tradeHistoryTo.isEmpty()
                    ? LocalDate.now(tradeHistoryZone)
                    : LocalDate.parse(tradeHistoryTo),
                timeSeriesResult.summary()));
    // 월 단위 쪼갬만 싣는다. 해 단위는 아래 '연도별 성과' 표가 이미 같은 줄을 답하므로 두 표가
    // 되풀이하게 되고, 그렇다고 달 단위를 통째로 싣자니 전 구간이 148 행이다(실측 2026-09-03:
    // breakdown 만 106.6 KB, 응답이 72.7 -> 162.7 KB).
    //
    // 다만 말없이 버리면 표가 통째로 사라져 화면에서 찾을 수가 없다 - 기본 화면인 '전체' 가
    // 정확히 그 경우다. 버린 자리에 왜 없는지와 어떻게 보는지를 남긴다.
    var breakdownRows =
        timeSeriesResult != null && timeSeriesResult.breakdown() != null
            ? timeSeriesResult.breakdown()
            : List.<TradeProfitPeriodSummary>of();
    boolean monthlyBreakdown =
        !breakdownRows.isEmpty() && "MONTH".equals(breakdownRows.get(0).unit());
    model.addAttribute("periodBreakdown", monthlyBreakdown ? breakdownRows : List.of());
    model.addAttribute("periodBreakdownNote", periodBreakdownNote(breakdownRows));
    var snapshots =
        snapshotFuture == null
            ? Map.<String, List<HoldingsSnapshotItem>>of()
            : StockAsyncSupport.join(snapshotFuture);
    if (snapshots == null) {
      snapshots = Map.of();
    }
    // 제외 토글: 핵심 태그가 달린 종목이 있어야 낸다. 제외 중이면 그 종목이 스냅샷에 없으므로 비중은 못 낸다.
    model.addAttribute("coreHoldingTagged", !coreStockItemIds.isEmpty());
    model.addAttribute("coreHoldingExcluded", excludedApplied);
    if (!coreStockItemIds.isEmpty()) {
      List<String> coreNames =
          stockItemList.stream()
              .filter(item -> item.id() != null && coreStockItemIds.contains(item.id()))
              .map(StockItem::name)
              .filter(Objects::nonNull)
              .toList();
      model.addAttribute("coreHoldingName", coreNames.size() == 1 ? coreNames.get(0) : null);
      model.addAttribute("coreHoldingCount", coreNames.size());
      if (!excludedApplied) {
        BigDecimal coreWeightPct =
            StockCoreHoldingUtil.snapshotWeightPct(
                snapshots.get(contributionEnd.toString()), coreStockItemIds);
        if (coreWeightPct != null) {
          model.addAttribute("coreHoldingWeightPct", coreWeightPct.toPlainString());
        }
      }
    }

    // 이름을 여기서 채운다. api-stock 의 TradeProfit 은 id 만 싣는 규약이라(응답에 이름 키 자체가
    // 없다 - 결함이 아니다. 다른 화면도 withNames 로 게이트에서 붙인다) 여기서 붙여야 하고, 스냅샷의
    // 이름은 기말에 들고 있는 종목만이라 그것만 믿으면 이미 다 판 종목이 전부 '-' 로 나가
    // "보유 중인 것만 나온다" 로 보인다(실측 2026-09-07: 44 줄 중 35 줄).
    Map<UUID, String> contributionNames = new LinkedHashMap<>();
    for (StockItem item : stockItemList) {
      if (item != null && item.id() != null && item.name() != null) {
        contributionNames.put(item.id(), item.name());
      }
    }
    // 이 화면도 평가액을 보여 주는데 그 값이 어느 날 종가 기준인지 적지 않고 있었다
    // (실측 2026-09-11: 평가값을 보여 주는 여섯 화면 중 대시보드·자산 현황·종목 상세·계좌 상세 넷은 적고 여기만 없었다).
    // 종목별 손익 목록에 종목마다 쓰인 종가 일자가 들어 있으니 그중 가장 늦은 날을 쓴다.
    List<TradeProfit> stockRealizedList =
        stockRealizedFuture == null
            ? List.<TradeProfit>of()
            : StockAsyncSupport.join(stockRealizedFuture);
    List<TradeProfit> priceBasisHoldings =
        priceBasisFuture == null
            ? List.<TradeProfit>of()
            : StockAsyncSupport.join(priceBasisFuture);
    LocalDate growthPriceBasisDate =
        StockPriceBasisUtil.priceBasisDateWithFallback(priceBasisHoldings);
    model.addAttribute("priceBasisDate", growthPriceBasisDate);
    // 그 날 시세를 장중에 받았으면 "종가" 가 아니라 받은 시각을 적는다(2026-10-02).
    model.addAttribute(
        "priceBasisIntradayTime",
        StockPriceBasisUtil.intradayTime(priceBasisHoldings, growthPriceBasisDate));
    var contributions =
        StockContributionUtil.of(
            contributionStart != null ? snapshots.get(contributionStart.toString()) : null,
            snapshots.get(contributionEnd.toString()),
            stockRealizedList,
            contributionDividendFuture == null
                ? Map.<UUID, BigDecimal>of()
                : StockAsyncSupport.join(contributionDividendFuture),
            contributionNames);
    // 합계는 접기 전 전체를 더한 값이다 - 접었다고 합계가 달라지면 위 카드와 어긋난다.
    model.addAttribute("stockContributionTotal", StockContributionUtil.total(contributions));
    var foldedContributions =
        StockContributionUtil.fold(contributions, StockContributionUtil.DEFAULT_VISIBLE);
    model.addAttribute("stockContributions", foldedContributions.rows());
    model.addAttribute("stockContributionOthers", foldedContributions.others());
    model.addAttribute("stockContributionOthersCount", foldedContributions.othersCount());
    var yearlyCosts = StockAsyncSupport.join(yearlyCostFuture);
    model.addAttribute("yearlyCosts", yearlyCosts != null ? yearlyCosts : List.of());
    model.addAttribute(
        "yearlySummaries",
        timeSeriesResult != null && timeSeriesResult.yearly() != null
            ? timeSeriesResult.yearly()
            : List.of());

    // 날짜 네비게이션의 "이전" 가드용 최초 데이터 일자.
    // 전 기간 시계열을 다시 집계하면(기간 제거 timeSeries) 이 화면에서만 초 단위가 걸렸다.
    // 집계 엔드포인트 1회로 대체한다.
    var zone = resolveZoneIdOrDefault(request.getTimeZone());
    var firstDateResponse = StockAsyncSupport.join(dataFirstDateFuture);
    Instant firstInstant = firstDateResponse.tradeFirstDate();
    if (firstDateResponse.dividendFirstDate() != null
        && (firstInstant == null || firstDateResponse.dividendFirstDate().isBefore(firstInstant))) {
      firstInstant = firstDateResponse.dividendFirstDate();
    }
    LocalDate dataFirstDate = firstInstant != null ? firstInstant.atZone(zone).toLocalDate() : null;

    model.addAttribute("timeSeries", timeSeries);
    model.addAttribute("dataFirstDate", dataFirstDate != null ? dataFirstDate.toString() : "");
    model.addAttribute("rangeMode", effectiveRangeMode);
    model.addAttribute("startDate", request.getStartDate());
    model.addAttribute("endDate", request.getEndDate());
    model.addAttribute("timeZone", request.getTimeZone());

    // Detail filter form model. Like realized-profit: when a date range is chosen,
    // narrow the account/stock dropdowns to items that have trades in that range,
    // but keep previously-selected items visible even if absent from the range.
    List<Account> filteredAccountList;
    List<StockItem> filteredStockItemList;
    if (clientProvidedRange) {
      // id 집합만 쓰므로 이름을 붙이지 않는다. 예전에는 이름 붙이기 안에서 계좌·종목 목록을
      // 한 번씩 더 읽어, 이 프래그먼트 한 건이 종목 목록을 3번·계좌 목록을 2번 조회했다(실측).
      var dateRangeEnriched = new ArrayList<>(StockAsyncSupport.join(dateRangeProfitFuture));
      Set<UUID> tradeAccountIds =
          dateRangeEnriched.stream()
              .map(tp -> tp.accountId())
              .filter(Objects::nonNull)
              .collect(Collectors.toSet());
      Set<UUID> tradeStockIds =
          dateRangeEnriched.stream()
              .map(tp -> tp.stockItemId())
              .filter(Objects::nonNull)
              .collect(Collectors.toSet());
      filteredAccountList =
          accountList.stream().filter(a -> tradeAccountIds.contains(a.id())).toList();
      filteredStockItemList =
          stockItemList.stream().filter(s -> tradeStockIds.contains(s.id())).toList();
    } else {
      filteredAccountList = accountList;
      filteredStockItemList = stockItemList;
    }

    Set<UUID> availableAccountIds =
        accountList.stream().map(a -> a.id()).collect(Collectors.toSet());
    // 여기 값은 드롭다운의 선택 표시에 쓰인다. 없는 id 가 하나라도 섞이면 선택 자체를 지워서,
    // 데이터는 계좌로 걸러져 있는데 드롭다운만 "전체"로 보이는 어긋남이 있었다(실측: 응답 차이가
    // option 의 selected 속성 한 곳뿐). 유효한 id 만 남긴다.
    List<UUID> effectiveAccountIds = retainAvailableIds(requestedAccountIds, availableAccountIds);
    if (effectiveAccountIds == null) {
      effectiveAccountIds = List.of();
    }

    Set<UUID> availableStockIds =
        stockItemList.stream().map(s -> s.id()).collect(Collectors.toSet());
    List<UUID> effectiveStockItemIds =
        (requestedStockItemIds != null && availableStockIds.containsAll(requestedStockItemIds))
            ? requestedStockItemIds
            : (stockTagSelection.hasFilter() ? List.of() : requestedStockItemIds);
    if (effectiveStockItemIds == null) {
      effectiveStockItemIds = List.of();
    }

    // Final dropdown lists: narrowed list + previously-selected items not in range.
    List<Account> finalAccountList;
    if (clientProvidedRange) {
      finalAccountList =
          withSelectedFirst(filteredAccountList, accountList, requestedAccountIds, a -> a.id());
    } else {
      finalAccountList = new ArrayList<>(filteredAccountList);
    }

    List<StockItem> finalStockItemList;
    if (clientProvidedRange) {
      finalStockItemList =
          withSelectedFirst(
              filteredStockItemList, stockItemList, requestedStockItemIds, s -> s.id());
    } else {
      finalStockItemList = new ArrayList<>(filteredStockItemList);
    }

    model.addAttribute("accountList", finalAccountList);
    model.addAttribute("stockItemList", finalStockItemList);
    model.addAttribute("stockTagList", getAvailableStockTags(stockItemList));
    model.addAttribute("selectedAccountIds", effectiveAccountIds);
    model.addAttribute("selectedStockItemIds", effectiveStockItemIds);
    model.addAttribute("selectedStockTags", selectedStockTags);
    // 껍데기(CompletionException)를 벗기는 규칙은 StockAsyncSupport.join 한 곳에만 둔다.
    model.addAttribute("tradeHistoryData", StockAsyncSupport.join(tradeHistoryFuture));
    return "stock/htmx/asset-growth";
  }

  /**
   * 기간 요약 값을 화면 모델에 실는다. 요약이 없으면 '계산 불가'로 렌더된다.
   *
   * <p>같은 패키지의 테스트가 직접 부를 수 있게 package-private 이다 &mdash; 요약에 필드를 늘리고 <b>여기에 넣는 것을 잊으면</b> 화면은 조용히
   * "계산 불가" 를 그린다. api-stock 이 값을 못 낸 것과 구분되지 않아, 원인을 엉뚱한 곳에서 찾게 된다.
   */
  void addPeriodSummaryAttributes(Model model, TradeProfitTimeSeriesSummary summary) {
    model.addAttribute("periodReturnRatePct", summary != null ? summary.growthRatePct() : null);
    model.addAttribute("returnCalculable", summary != null && summary.growthRatePct() != null);
    model.addAttribute(
        "timeWeightedReturnPct", summary != null ? summary.timeWeightedReturnPct() : null);
    model.addAttribute("periodProfit", summary != null ? summary.periodProfit() : null);
    model.addAttribute("principalDelta", summary != null ? summary.principalDelta() : null);
    model.addAttribute("unrealizedStart", summary != null ? summary.unrealizedStart() : null);
    model.addAttribute("unrealizedEnd", summary != null ? summary.unrealizedEnd() : null);
    model.addAttribute("unrealizedEndPct", summary != null ? summary.unrealizedEndPct() : null);
    model.addAttribute("recoveredAmount", summary != null ? summary.recoveredAmount() : null);
    model.addAttribute("netNewProfit", summary != null ? summary.netNewProfit() : null);
    model.addAttribute("maxDrawdownPct", summary != null ? summary.maxDrawdownPct() : null);
    model.addAttribute(
        "maxDrawdownPeakDate", summary != null ? summary.maxDrawdownPeakDate() : null);
    model.addAttribute(
        "maxDrawdownTroughDate", summary != null ? summary.maxDrawdownTroughDate() : null);
    model.addAttribute("currentDrawdownPct", summary != null ? summary.currentDrawdownPct() : null);
    model.addAttribute("openingValue", summary != null ? summary.openingValue() : null);
    model.addAttribute("closingValue", summary != null ? summary.closingValue() : null);
    model.addAttribute(
        "periodProfitRatePct", summary != null ? summary.periodProfitRatePct() : null);
    model.addAttribute("peakValue", summary != null ? summary.peakValue() : null);
    model.addAttribute("peakValueDate", summary != null ? summary.peakValueDate() : null);
    model.addAttribute("troughValue", summary != null ? summary.troughValue() : null);
    model.addAttribute("troughValueDate", summary != null ? summary.troughValueDate() : null);
  }

  @GetMapping("/holdings-snapshot")
  public String holdingsSnapshot(
      @RequestParam(required = false) String date,
      @RequestParam(required = false) String accountId,
      @RequestParam(required = false) String timeZone,
      @RequestParam(required = false) List<UUID> accountIdList,
      @RequestParam(required = false) List<UUID> stockItemIdList,
      @RequestParam(required = false) boolean excludeCore,
      Model model) {
    var userId = UserUtil.getUserId();
    if (userId == null) {
      return loginRequiredView(model);
    }
    if (date == null || date.isBlank()) {
      model.addAttribute("holdings", List.of());
      model.addAttribute("date", "");
      return "stock/htmx/holdings-snapshot";
    }
    var params = new org.springframework.util.LinkedMultiValueMap<String, String>();
    params.add("userId", userId.toString());
    params.add("date", date);
    if (accountId != null && !accountId.isBlank()) {
      params.add("accountId", accountId);
    }
    // 일자 집계 기준 타임존. 빠뜨리면 api-stock 이 서버 기본 타임존으로 계산해
    // 컨테이너가 UTC 인 환경에서 클릭한 날짜와 하루 어긋난다.
    if (timeZone != null && !timeZone.isBlank()) {
      params.add("timeZone", timeZone);
    }
    List<HoldingsSnapshotItem> holdings;
    boolean listFiltered =
        (accountIdList != null && !accountIdList.isEmpty())
            || (stockItemIdList != null && !stockItemIdList.isEmpty());
    if (listFiltered) {
      // 단건 스냅숏은 계좌 하나만 받는다 - 화면의 다중 필터는 날짜 하나짜리 묶음 호출로(기초 · 기말 스냅숏과 같은 길).
      var batchParams = new org.springframework.util.LinkedMultiValueMap<String, String>();
      batchParams.add("userId", userId.toString());
      batchParams.add("dates", date);
      if (accountIdList != null) {
        accountIdList.stream()
            .filter(java.util.Objects::nonNull)
            .forEach(id -> batchParams.add("accountIdList", id.toString()));
      }
      if (stockItemIdList != null) {
        stockItemIdList.stream()
            .filter(java.util.Objects::nonNull)
            .forEach(id -> batchParams.add("stockItemIdList", id.toString()));
      }
      if (timeZone != null && !timeZone.isBlank()) {
        batchParams.add("timeZone", timeZone);
      }
      var batch = tradeProfitClient.holdingsSnapshotBatch(batchParams);
      holdings = batch != null ? emptyIfNull(batch.get(date)) : List.of();
    } else {
      holdings = emptyIfNull(tradeProfitClient.holdingsSnapshot(params));
    }
    if (excludeCore) {
      Set<UUID> core =
          StockCoreHoldingUtil.coreStockItemIds(emptyIfNull(stockItemClient.getStockItems()));
      holdings = holdings.stream().filter(item -> !core.contains(item.stockItemId())).toList();
    }
    model.addAttribute("holdings", holdings);
    model.addAttribute("date", date);
    return "stock/htmx/holdings-snapshot";
  }

  /** 매매 이력 패널의 페이징 링크에 붙일 필터 질의 문자열(비어 있으면 ""). */
  private static String tradeHistoryFilterQuery(
      List<UUID> accountIdList, List<UUID> stockItemIdList) {
    StringBuilder sb = new StringBuilder();
    if (accountIdList != null) {
      for (UUID id : accountIdList) {
        if (id != null) sb.append("&accountIdList=").append(id);
      }
    }
    if (stockItemIdList != null) {
      for (UUID id : stockItemIdList) {
        if (id != null) sb.append("&stockItemIdList=").append(id);
      }
    }
    return sb.toString();
  }

  /** 주소로 받은 두 날짜의 앞뒤를 바로잡는다(둘 다 있을 때만). 읽지 못하는 값은 그대로 두어 아래에서 같은 안내로 걸린다. */
  private static String[] orderedDayParams(String from, String to) {
    if (from == null || from.isBlank() || to == null || to.isBlank()) {
      return new String[] {from, to};
    }
    LocalDate fromDay = parseDayParam("from", from);
    LocalDate toDay = parseDayParam("to", to);
    return fromDay.isAfter(toDay) ? new String[] {to, from} : new String[] {from, to};
  }

  /** 주소에서 온 날짜 문자열을 읽는다. 못 읽으면 어느 값인지 이름을 달아 던진다(오류 화면이 그 이름을 쓴다). */
  private static LocalDate parseDayParam(String name, String value) {
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException ex) {
      throw new StockDateParamException(name, ex);
    }
  }

  /**
   * 매매 이력 거래 조회 파라미터. 조기 발사와 일반 경로가 반드시 같은 값을 쓰도록 한 곳에서 만든다.
   *
   * <p>이 패널은 화면의 계좌/종목 필터를 전혀 싣지 않고 있었다. 위 차트는 필터를 타는데 아래 목록만 전체를 보여줘서, 계좌를 바꿔도 목록이 그대로였다(실측: 서로 다른
   * 세 계좌에서 매매 20건이 완전히 동일했고, API 로 보면 각 계좌의 실제 거래는 전부 달랐다).
   */
  private org.springframework.util.MultiValueMap<String, String> tradeHistoryParams(
      UUID userId, String from, String to, List<UUID> accountIdList, List<UUID> stockItemIdList) {
    Instant tradeStart =
        (from != null && !from.isBlank())
            ? parseDayParam("from", from).atStartOfDay(ZoneOffset.UTC).toInstant()
            : null;
    // 종료는 '그 다음 날 0시'가 아니라 '그 날의 마지막 순간'이어야 한다. 백엔드는 endDate 를
    // isAfter 로만 걸러내므로(= 경계 포함), 다음 날 0시를 그대로 주면 그 시각 거래가 범위에 들어온다.
    // 거래 시각이 모두 자정(T00:00:00Z)이라 종료일 다음 날 거래가 통째로 딸려왔다
    // (실측: 2026-08-01~2026-08-18 조회에 08-19 거래 5건이 섞여 10행).
    Instant tradeEnd =
        (to != null && !to.isBlank())
            ? parseDayParam("to", to)
                .plusDays(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .minusMillis(1)
            : null;
    return new TradeSearchRequest(userId, accountIdList, stockItemIdList, tradeStart, tradeEnd)
        .toParams();
  }

  /** 거래 조회를 호출부가 이미 던져 뒀으면 그 future 를 그대로 쓴다. */
  private TradeHistoryData buildTradeHistoryData(
      UUID userId,
      String from,
      String to,
      int page,
      int size,
      List<StockItem> preloadedStockItems,
      List<UUID> accountIdList,
      List<UUID> stockItemIdList,
      CompletableFuture<List<TradeResponse>> preTradesFuture,
      CompletableFuture<List<Account>> preAccountsFuture) {
    var allFromApi =
        preTradesFuture != null
            ? StockAsyncSupport.join(preTradesFuture)
            : emptyIfNull(
                tradeClient.findTrades(
                    tradeHistoryParams(userId, from, to, accountIdList, stockItemIdList)));

    List<StockItem> stockItems =
        preloadedStockItems != null
            ? preloadedStockItems
            : emptyIfNull(stockItemClient.getStockItems());
    Map<UUID, String> stockItemNames =
        stockItems.stream().collect(Collectors.toMap(StockItem::id, StockItem::name, (l, r) -> l));

    // 계좌명이 없으면 같은 날 같은 값의 다른 계좌 거래가 화면에서 완전히 같은 줄이 된다.
    // 실측 2026-09-10: 258행 중 2쌍(2026-09-02 · 2026-07-02 한 ETF)이
    // 연금 계좌/연금 계좌 로 갈리는 별개 거래인데 구분할 길이 없었다. 매매 화면의 같은 표는 계좌 열이 있다.
    // 자산성장 화면은 계좌를 이미 던져 뒀다 - 그 future 를 받으면 같은 요청에서 두 번 부르지 않는다.
    List<Account> accounts =
        preAccountsFuture != null
            ? StockAsyncSupport.join(preAccountsFuture)
            : emptyIfNull(accountClient.getAccountsByUserId(userId));
    Map<UUID, String> accountNames =
        accounts.stream().collect(Collectors.toMap(Account::id, Account::name, (l, r) -> l));

    var allTrades =
        allFromApi.stream()
            .map(t ->
                t.withStockItemName(
                    stockItemNames.getOrDefault(t.stockItemId(), msg("stock.label.unknown"))))
            .sorted(
                Comparator.comparing(
                    TradeResponse::tradeDate, Comparator.nullsLast(Comparator.reverseOrder())))
            .collect(Collectors.toCollection(ArrayList::new));

    BigDecimal totalBuy =
        allTrades.stream()
            .filter(t -> t.type() == TradeType.BUY)
            .map(t -> t.amount() != null ? t.amount() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal totalSell =
        allTrades.stream()
            .filter(t -> t.type() == TradeType.SELL)
            .map(t -> t.amount() != null ? t.amount() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal totalRealizedProfit =
        allTrades.stream()
            .filter(t -> t.type() == TradeType.SELL)
            .map(t -> t.realizedProfit() != null ? t.realizedProfit() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal totalFee =
        allTrades.stream()
            .map(t -> t.fee() != null ? t.fee() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal totalTax =
        allTrades.stream()
            .map(t -> t.tax() != null ? t.tax() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    int totalItems = allTrades.size();
    // 2026-09-12 까지 size <= 0 이면 조용히 20 으로 바꿨고 위끝은 아예 없었다. 형제 값들이 이미
    // 이름을 들고 끊는 마당에(sort · timeZone · size=abc) 이것만 다른 수로 바꿔 그릴 까닭이 없다.
    size = StockPageSizeUtil.resolve("size", size);
    int totalPages = totalItems > 0 ? (int) Math.ceil((double) totalItems / size) : 0;
    // A page below one is not a page. The top end still clamps: the list can shrink between two
    // visits and a bookmarked page 10 should open at the last page rather than be refused.
    page = StockPageNumberUtil.resolve("page", page);
    int currentPage = Math.min(page, Math.max(1, totalPages));
    int fromIdx = (currentPage - 1) * size;
    int toIdx = Math.min(fromIdx + size, totalItems);
    List<TradeResponse> pagedTrades =
        fromIdx < totalItems ? allTrades.subList(fromIdx, toIdx) : Collections.emptyList();

    String periodFrom = (from != null && !from.isBlank()) ? from : "";
    String periodTo = (to != null && !to.isBlank()) ? to : "";
    String tradePeriod =
        periodFrom.isEmpty() && periodTo.isEmpty()
            ? msg("stock.label.period.all")
            : periodFrom + (periodTo.isEmpty() ? "" : " ~ " + periodTo);

    return new TradeHistoryData(
        pagedTrades,
        totalItems,
        currentPage,
        totalPages,
        size,
        periodFrom,
        periodTo,
        totalBuy,
        totalSell,
        totalRealizedProfit,
        totalFee,
        totalTax,
        accountNames,
        allTrades.stream().filter(t -> t.type() == TradeType.SELL).count(),
        tradePeriod,
        new Pagination(
            new PageImpl<>(pagedTrades, PageRequest.of(currentPage - 1, size), totalItems)));
  }

  /** 매매 이력 패널이 쓰는 값 묶음. 프래그먼트 응답과 자산성장 화면 인라인 렌더가 같은 계산을 공유한다. */
  public record TradeHistoryData(
      List<TradeResponse> trades,
      int totalItems,
      int currentPage,
      int totalPages,
      int pageSize,
      String from,
      String to,
      BigDecimal totalBuy,
      BigDecimal totalSell,
      BigDecimal totalRealizedProfit,
      BigDecimal totalFee,
      BigDecimal totalTax,
      /** 계좌 id -> 이름. 상세 줄에 계좌를 찍어 같은 날 같은 값의 다른 계좌 거래를 구분한다. */
      Map<UUID, String> accountNames,
      /**
       * 기간 전체의 매도 건수.
       *
       * <p>실현손익 카드의 금액은 기간 전체인데 건수만 현재 페이지에서 세고 있었다 &mdash; 실측 2026-09-10: 자산성장 화면이 "실현손익 +N · 매도
       * 0건(페이지 기준)" 이라고 했다. 1페이지가 최근 매수로만 차 있어 0 이 나온 것이다. 같은 카드를 매매 화면은 "매도 55건" 으로 보여준다(원장도 55).
       * 한 카드 안에서 금액과 건수의 범위가 달랐다.
       */
      long totalSellCount,
      String tradePeriod,
      Pagination pagination) {}

  private static TradeHistoryData emptyTradeHistory(String from, String to, int size) {
    return new TradeHistoryData(
        List.of(),
        0,
        1,
        0,
        size,
        from == null ? "" : from,
        to == null ? "" : to,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        Map.of(),
        0L,
        "",
        null);
  }

  /**
   * 연도별 계좌 · 종목 손익. 조회 기간과 상관없이 전체 연도를 낸다(한 해만 보면 흐름이 안 보인다) - 계좌 · 종목 · 핵심 제외 필터는 화면을 따른다.
   *
   * <p>계좌마다 보유를 받아야 해서 본문을 먼저 보이고 뒤이어 부른다.
   */
  @BlueskyPreAuthorize
  @GetMapping("/asset-growth/yearly-flow")
  public String yearlyFlow(
      @RequestParam(required = false) List<UUID> accountIdList,
      @RequestParam(required = false) List<UUID> stockItemIdList,
      @RequestParam(required = false) String timeZone,
      @RequestParam(required = false) boolean excludeCore,
      Model model) {
    var userId = UserUtil.getUserId();
    if (userId == null) {
      return loginRequiredView(model);
    }
    ZoneId zone = StockZoneUtil.resolve(timeZone);
    var accountsFuture =
        CompletableFuture.supplyAsync(
            () -> emptyIfNull(accountClient.getAccountsByUserId(userId)), stockRemoteCallExecutor);
    var stockItemsFuture =
        CompletableFuture.supplyAsync(
            () -> emptyIfNull(stockItemClient.getStockItems()), stockRemoteCallExecutor);
    var tradesFuture =
        CompletableFuture.supplyAsync(
            () ->
                emptyIfNull(
                    tradeClient.findTrades(
                        new TradeSearchRequest(userId, null, stockItemIdList, null, null)
                            .toParams())),
            stockRemoteCallExecutor);
    var dividendRequest = new DividendRequest();
    dividendRequest.setUserId(userId);
    dividendRequest.setStockItemIdList(stockItemIdList);
    var dividendsFuture =
        CompletableFuture.supplyAsync(
            () -> emptyIfNull(dividendClient.findDividends(dividendRequest.toParams())),
            stockRemoteCallExecutor);

    Map<UUID, String> accountNames = new LinkedHashMap<>();
    for (Account account : StockAsyncSupport.join(accountsFuture)) {
      if (accountIdList == null
          || accountIdList.isEmpty()
          || accountIdList.contains(account.id())) {
        accountNames.put(account.id(), account.name());
      }
    }
    List<TradeResponse> trades = StockAsyncSupport.join(tradesFuture);
    List<YearlyProfitFlowUtil.Entry> entries = List.of();
    if (!trades.isEmpty()) {
      LocalDate today = LocalDate.now(zone);
      int firstYear =
          trades.stream()
              .mapToInt(trade -> StockZoneUtil.recordedDate(trade.tradeDate(), zone).getYear())
              .min()
              .getAsInt();
      List<LocalDate> yearEnds = YearlyProfitFlowUtil.yearEnds(firstYear, today);
      Map<UUID, CompletableFuture<Map<String, List<HoldingsSnapshotItem>>>> snapshotFutures =
          new LinkedHashMap<>();
      for (UUID accountId : accountNames.keySet()) {
        var params = new org.springframework.util.LinkedMultiValueMap<String, String>();
        params.add("userId", userId.toString());
        params.add("accountIdList", accountId.toString());
        yearEnds.forEach(date -> params.add("dates", date.toString()));
        params.add("timeZone", zone.getId());
        emptyIfNull(stockItemIdList).forEach(id -> params.add("stockItemIdList", id.toString()));
        snapshotFutures.put(
            accountId,
            CompletableFuture.supplyAsync(
                () -> tradeProfitClient.holdingsSnapshotBatch(params), stockRemoteCallExecutor));
      }
      Map<UUID, Map<String, List<HoldingsSnapshotItem>>> snapshots = new LinkedHashMap<>();
      snapshotFutures.forEach((id, future) -> snapshots.put(id, StockAsyncSupport.join(future)));
      entries =
          YearlyProfitFlowUtil.entries(
              yearEnds, snapshots, trades, StockAsyncSupport.join(dividendsFuture), zone);
    }
    List<StockItem> stockItems = StockAsyncSupport.join(stockItemsFuture);
    Set<UUID> hidden =
        excludeCore ? StockCoreHoldingUtil.coreStockItemIds(stockItems) : Set.<UUID>of();
    entries =
        entries.stream()
            .filter(entry -> accountNames.containsKey(entry.accountId()))
            .filter(entry -> !hidden.contains(entry.stockItemId()))
            .toList();
    Map<UUID, String> stockNames = new LinkedHashMap<>();
    stockItems.forEach(item -> stockNames.put(item.id(), item.name()));
    model.addAttribute(
        "accountFlow",
        YearlyProfitFlowUtil.flow(entries, YearlyProfitFlowUtil.Entry::accountId, accountNames));
    model.addAttribute(
        "stockFlow",
        YearlyProfitFlowUtil.flow(entries, YearlyProfitFlowUtil.Entry::stockItemId, stockNames));
    return "stock/htmx/fragments/yearlyProfitFlow";
  }

  @GetMapping("/trade-history")
  public String tradeHistory(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) List<UUID> accountIdList,
      @RequestParam(required = false) List<UUID> stockItemIdList,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(required = false) String timeZone,
      @RequestParam(required = false) boolean excludeCore,
      Model model) {
    var userId = UserUtil.getUserId();
    // 로그인이 풀렸는데 빈 목록을 그리면 "해당 기간의 매매 내역이 없습니다" 로 보여, 사용자는 데이터가
    // 없다고 오해한다(실측: 세션 만료 상태에서 다른 조각은 모두 "로그인이 필요합니다" 인데 이 조각만
    // 빈 결과였다). 같은 상황이면 같은 안내를 돌려준다.
    if (userId == null) {
      return loginRequiredView(model);
    }
    // 뒤집힌 기간은 목록 화면들과 같은 규칙으로 바로잡는다 - 실측 2026-09-11: 이 조각만 뒤집힌 채로 물어봐
    // 배지가 "2026-09-11 ~ 2026-01-01" 로 뜨고 "해당 기간의 매매 내역이 없습니다" 가 나왔다.
    String[] orderedDays = orderedDayParams(from, to);
    from = orderedDays[0];
    to = orderedDays[1];
    // 화면의 계좌/종목 필터를 그대로 이어받는다. 없으면 예전처럼 전체를 본다.
    // 핵심 제외는 id 목록 대신 표식으로 온다 - 화면(자산 성장 본문)과 같은 규칙으로 "핵심 태그 아닌 모든 종목" 을 다시 만든다.
    // 핵심 태그 종목이 없으면 거르지 않는다(본문과 같은 조건, 검토 지적 2026-10-29). 남는 종목이 없으면 빈 목록 - 빈 id 목록은 API 에서 '필터 없음'
    // 이다.
    List<UUID> effectiveStockIds = stockItemIdList;
    boolean excludedApplied = false;
    if (excludeCore && (stockItemIdList == null || stockItemIdList.isEmpty())) {
      List<StockItem> stockItems = emptyIfNull(stockItemClient.getStockItems());
      Set<UUID> core = StockCoreHoldingUtil.coreStockItemIds(stockItems);
      if (!core.isEmpty()) {
        excludedApplied = true;
        effectiveStockIds =
            stockItems.stream()
                .map(StockItem::id)
                .filter(id -> id != null && !core.contains(id))
                .toList();
      }
    }
    TradeHistoryData data =
        excludedApplied && effectiveStockIds.isEmpty()
            ? emptyTradeHistory(from, to, size)
            : buildTradeHistoryData(
                userId, from, to, page, size, null, accountIdList, effectiveStockIds, null, null);
    addTradeHistoryAttributes(model, data, StockZoneUtil.resolve(timeZone));
    model.addAttribute(
        "tradeHistoryFilterQuery",
        excludedApplied
            ? tradeHistoryFilterQuery(accountIdList, null) + "&excludeCore=true"
            : tradeHistoryFilterQuery(accountIdList, stockItemIdList));
    return "stock/htmx/tradeHistory";
  }

  private static void addTradeHistoryAttributes(Model model, TradeHistoryData data, ZoneId zone) {
    // 날짜 칸은 이 화면의 기간 표시와 같은 존으로 찍는다. timeZone 이 없으면 예전처럼 서버 존이다.
    model.addAttribute("zone", zone);
    model.addAttribute("trades", data.trades());
    model.addAttribute("totalItems", data.totalItems());
    model.addAttribute("totalPages", data.totalPages());
    model.addAttribute("pagination", data.pagination());
    model.addAttribute("pageSize", data.pageSize());
    model.addAttribute("from", data.from());
    model.addAttribute("to", data.to());
    model.addAttribute("totalBuy", data.totalBuy());
    model.addAttribute("totalSell", data.totalSell());
    model.addAttribute("totalRealizedProfit", data.totalRealizedProfit());
    model.addAttribute("totalFee", data.totalFee());
    model.addAttribute("totalTax", data.totalTax());
    model.addAttribute("totalSellCount", data.totalSellCount());
    model.addAttribute("accountNames", data.accountNames());
    model.addAttribute("tradePeriod", data.tradePeriod());
  }

  /**
   * 달 단위 표를 낼 수 없을 때 그 자리에 남길 까닭. 낼 수 있으면 빈 문자열이다.
   *
   * <p>실측 2026-09-11: 세 경우가 <b>말없이</b> 사라져 있었다 &mdash; 기간에 기록이 없을 때, '이번달', '하루'. 셋 다 H2 가 통째로 빠져
   * 제목 차례가 H1 &rarr; H3 으로 건너뛰었다(axe heading-order, 라이트·다크 각 1 건).
   *
   * <p>버리는 판단 자체는 옳다 &mdash; 해 단위는 아래 '연도별 성과' 가 같은 줄을 답하고, 그렇다고 달 단위를 통째로 실으면 전 구간이 148 행이다(실측
   * 2026-09-03: breakdown 만 106.6 KB, 응답이 72.7 &rarr; 162.7 KB). 틀린 것은 <b>말없이</b> 버린 쪽이었다. 기본 화면인
   * '전체' 가 정확히 이 경우라 표가 통째로 사라졌고, 기능이 있는지조차 알 수 없었다.
   */
  String periodBreakdownNote(List<TradeProfitPeriodSummary> breakdownRows) {
    // 판단은 한 곳에 둔다(종목 상세도 같은 규칙을 쓴다) - 문구만 이 화면의 MessageSource 가 찾는다.
    String key = StockBreakdownNoteUtil.noteKey(breakdownRows, true);
    return key.isEmpty() ? "" : msg(key);
  }

  /**
   * 핵심 보유를 뺄지. 폼의 hidden(현재 제외 중)과 누른 버튼(제외/해제)의 값이 함께 올 수 있어 목록으로 받는다.
   *
   * <p>거짓 값이 하나라도 있으면 '해제' 다 &mdash; 해제 버튼은 hidden 이 살아 있는 채로 눌리기 때문이다.
   */
  static boolean resolveExcludeCore(List<String> values) {
    if (values == null || values.isEmpty()) {
      return false;
    }
    for (String value : values) {
      if (value == null || !"true".equalsIgnoreCase(value.trim())) {
        return false;
      }
    }
    return true;
  }

  /** 화면의 계좌 · 종목 필터 id 를 그대로 싣는다(null id 는 뺀다). 연도별 세금 · 비용과 기초 · 기말 보유가 같은 두 고리를 한 벌씩 들고 있었다. */
  static void addFilterIds(
      org.springframework.util.MultiValueMap<String, String> params, TradeProfitRequest request) {
    if (request.getAccountIdList() != null) {
      for (UUID id : request.getAccountIdList()) {
        if (id != null) {
          params.add("accountIdList", id.toString());
        }
      }
    }
    if (request.getStockItemIdList() != null) {
      for (UUID id : request.getStockItemIdList()) {
        if (id != null) {
          params.add("stockItemIdList", id.toString());
        }
      }
    }
  }
}

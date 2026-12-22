package net.luversof.api.stock.service.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import net.luversof.api.stock.domain.MonthlyDividendPayout;
import net.luversof.api.stock.domain.OpenApiConfig;
import net.luversof.api.stock.domain.StockItem;
import net.luversof.api.stock.domain.StockItemTag;
import net.luversof.api.stock.domain.StockNews;
import net.luversof.api.stock.domain.StockPrediction;
import net.luversof.api.stock.domain.StockPredictionGrade;
import net.luversof.api.stock.domain.StockPriceHistory;
import net.luversof.api.stock.repository.MonthlyDividendPayoutRepository;
import net.luversof.api.stock.repository.StockItemRepository;
import net.luversof.api.stock.repository.StockItemTagRepository;
import net.luversof.api.stock.repository.StockNewsRepository;
import net.luversof.api.stock.repository.StockPredictionGradeRepository;
import net.luversof.api.stock.repository.StockPredictionRepository;
import net.luversof.api.stock.repository.StockPriceHistoryRepository;
import net.luversof.api.stock.repository.TradeRepository;
import net.luversof.api.stock.service.analysis.PredictionMath.Bar;
import net.luversof.api.stock.service.analysis.PredictionMath.Direction;
import net.luversof.api.stock.service.analysis.PredictionMath.Indicators;
import net.luversof.api.stock.service.kis.KisAuthService;
import net.luversof.api.stock.service.kis.KisStockPriceUpdateService;
import net.luversof.core.calendar.KrxTradingDays;
import tools.jackson.databind.json.JsonMapper;

/**
 * 시황 분석: 대상 종목 · 분석 입력 · 예측 저장 · 채점 · 적중률.
 *
 * <p>예측 자체는 바깥(작업 스케줄러가 돌리는 {@code claude -p})이 만들고 여기는 받아서 검증 · 저장만 한다. 기준일과 기준가는 받은 값을 믿지 않고 DB
 * 에서 다시 정한다.
 */
@Service
public class StockAnalysisService {

  private static final Logger log = LoggerFactory.getLogger(StockAnalysisService.class);

  /** 보유 종목 말고도 분석하고 싶은 종목에 붙이는 태그. */
  public static final String ANALYSIS_TAG = "analysis";

  static final int NEWS_DAYS = 2;
  static final int NEWS_PER_ITEM = 15;
  static final int NEWS_SUMMARY_CHARS = 300;
  static final int RECENT_CLOSES = 10;

  @Autowired private TradeRepository tradeRepository;
  @Autowired private StockItemRepository stockItemRepository;
  @Autowired private StockItemTagRepository stockItemTagRepository;
  @Autowired private StockPriceHistoryRepository stockPriceHistoryRepository;
  @Autowired private StockNewsRepository stockNewsRepository;
  @Autowired private StockPredictionRepository stockPredictionRepository;
  @Autowired private StockPredictionGradeRepository stockPredictionGradeRepository;
  @Autowired private JsonMapper jsonMapper;
  @Autowired private MarketContextService marketContextService;
  @Autowired private InvestorFlowService investorFlowService;

  @Autowired
  private net.luversof.api.stock.repository.StockMarketDailyRepository stockMarketDailyRepository;

  @Autowired private KisAuthService kisAuthService;
  @Autowired private MonthlyDividendPayoutRepository monthlyDividendPayoutRepository;

  public record NewsLine(
      String source, String title, String summary, String url, Instant publishedDate) {}

  public record AnalysisItem(
      String symbol,
      String name,
      LocalDate baseDate,
      BigDecimal lastClose,
      List<String> tags,
      Indicators indicators,
      List<BigDecimal> recentCloses,
      List<NewsLine> news,
      PredictionMath.BaseRates baseRates,
      PredictionMath.BaseRates recentBaseRates,
      DividendInfo dividend) {}

  /**
   * 분배(v3): 배당락일에는 분배금만큼 가격이 빠진다 - 월배당 ETF 의 D+1 · D+5 방향을 가르는 가장 큰 일정. 지급 이력의 마지막 기준일 · 분배금과 그
   * 패턴으로 추정한 다음 기준일 · 배당락일. lastYieldPct = 마지막 분배금 / 기준 종가(배당락일 예상 하락폭). 지급 이력이 없으면 null.
   */
  public record DividendInfo(
      LocalDate lastRecordDate,
      BigDecimal lastAmountPerShare,
      BigDecimal lastYieldPct,
      LocalDate estimatedNextRecordDate,
      LocalDate estimatedExDate) {}

  /**
   * market: 간밤 미국 · 환율 · 금리 · 국내 지수(모든 종목 공통, 2026-11-10 v2). investorFlows: 종목 코드 -> 외국인 · 기관
   * 순매수(백만 원, 2026-11-11). KIS 가 최근 약 30 거래일만 주어 오래된 리플레이 기준일이나 KIS 키가 없으면 비어 있다.
   */
  public record AnalysisInput(
      Instant generatedAt,
      MarketContextService.MarketContext market,
      List<AnalysisItem> items,
      Map<String, InvestorFlowService.InvestorFlow> investorFlows) {}

  public record PredictionInput(
      String symbol, Integer horizonDays, String direction, Integer confidence, String rationale) {}

  /**
   * 규칙 예측(사용자 결정 2026-11-19): KOSPI200 야간선물이 0.5% 이상 움직인 날, 규칙을 검증한 종목은 Claude 를 부르지 않고 야간선물 방향을
   * 그대로 쓴다. 리플레이(한 종목 245 일, v9)에서 그런 날 v9 의 D+1 판단은 야간선물 부호와 100% 같았고(적중 68.3), D+5 도 규칙이 55.7 로
   * v9 55.2 와 같거나 나았다. 0.5% 미만인 날(62 일)만 Claude 가 규칙보다 나았다(38.7 대 37.1).
   */
  static final Set<String> RULE_SYMBOLS = Set.of("005930");

  static final BigDecimal RULE_MIN_NIGHT_PCT = new BigDecimal("0.5");

  /** 야간선물이 이만큼 넘게 움직이면 규칙 확신도를 올린다. 구간별 적중률의 경계로도 쓴다. */
  static final BigDecimal NIGHT_BIG_PCT = new BigDecimal("1.5");

  /**
   * 장전가 갭이 이만큼(%) 넘으면 D+1 확신도 88: 247 일 갭 크기별 적중 2.5% 이상 87.9 (94/107) · 1.5 ~ 2.5% 59.5 · 0.5 ~
   * 1.5% 57.1 · 그 밑 44.7 (2026-11-22 확률 보정 - 처음엔 1.5% 이상을 80 하나로 묶었다).
   */
  static final BigDecimal PREMARKET_SURE_PCT = new BigDecimal("2.5");

  /**
   * 규칙 v10(2026-11-21): D+1 은 NXT 장전가(입력의 NXT_종목 change1dPct, 기준일 종가 대비) 방향을 따른다 - 리플레이 구간 247 일에서
   * 66.8 (현행 규칙 + v9 61.0), 야간선물과 엇갈린 날 13/19 대 4/19. 확신도는 장전가 크기별 적중: 2.5% 이상 88 · 0.5 ~ 2.5% 58 ·
   * 그 밑 45(동전 던지기, PREMARKET_SURE_PCT). 장전가가 없으면(08:00 전 · 휴장 · 실패) 야간선물 규칙. D+5 는 야간선물이 0.5% 이상일
   * 때만 규칙이고, 아니면 Claude 가 낸다 - 이때 Claude 의 D+1 은 버리고 규칙 D+1 을 쓴다(아침 작업 · replay.py).
   */
  public static List<PredictionInput> rulePredictions(
      BigDecimal nightChangePct, BigDecimal premarketPct, List<String> symbols) {
    if (premarketPct == null || premarketPct.signum() == 0) {
      return rulePredictions(nightChangePct, symbols);
    }
    BigDecimal abs = premarketPct.abs();
    int d1Confidence =
        abs.compareTo(PREMARKET_SURE_PCT) >= 0
            ? 88
            : abs.compareTo(RULE_MIN_NIGHT_PCT) >= 0 ? 58 : 45;
    String d1Direction = premarketPct.signum() > 0 ? Direction.UP.name() : Direction.DOWN.name();
    String rationale =
        "NXT 장전가가 기준일 종가 대비 "
            + premarketPct.stripTrailingZeros().toPlainString()
            + "% - 다음 날은 장전가 방향을 따른다(규칙 v10).";
    List<PredictionInput> night = rulePredictions(nightChangePct, symbols);
    return symbols.stream()
        .filter(RULE_SYMBOLS::contains)
        .distinct()
        .flatMap(symbol ->
            java.util.stream.Stream.concat(
                java.util.stream.Stream.of(
                    new PredictionInput(symbol, 1, d1Direction, d1Confidence, rationale)),
                night.stream().filter(p -> p.symbol().equals(symbol) && p.horizonDays() == 5)))
        .toList();
  }

  /** nightChangePct: 입력의 K200NF change1dPct. 규칙을 쓰지 않는 날 · 종목이면 빈 목록 - 그 종목은 Claude 가 분석한다. */
  public static List<PredictionInput> rulePredictions(
      BigDecimal nightChangePct, List<String> symbols) {
    if (nightChangePct == null || nightChangePct.abs().compareTo(RULE_MIN_NIGHT_PCT) < 0) {
      return List.of();
    }
    String direction = nightChangePct.signum() > 0 ? Direction.UP.name() : Direction.DOWN.name();
    // 확신도는 리플레이의 크기별 적중률: D+1 은 1.5% 이상 77 · 그 밑 56, D+5 는 55.
    int d1Confidence = nightChangePct.abs().compareTo(NIGHT_BIG_PCT) >= 0 ? 77 : 56;
    String rationale =
        "KOSPI200 야간선물 "
            + nightChangePct.stripTrailingZeros().toPlainString()
            + "% - 0.5% 이상 움직인 날은 야간선물 방향을 따른다(규칙).";
    return symbols.stream()
        .filter(RULE_SYMBOLS::contains)
        .distinct()
        .flatMap(symbol ->
            java.util.stream.Stream.of(
                new PredictionInput(symbol, 1, direction, d1Confidence, rationale),
                new PredictionInput(symbol, 5, direction, 55, rationale)))
        .toList();
  }

  /**
   * 빠진 기준일(사용자 요청 2026-11-19): 종목마다 최근 lookback 거래일 중 예측(운영 · 리플레이)이 하나도 없는 날. 아침 작업이 이 날들을 그 기준일
   * 다음 날 08:00 시점으로 분석해 채운다 - 사용량 한도 · API 장애로 빠진 날을 손으로 채우지 않게.
   */
  public List<LocalDate> missingDates(List<String> symbols, int lookback) {
    return missingDates(symbols, lookback, null);
  }

  /** 재분석 회차의 리플레이 이름 앞부분: "재분석 v10". 아침 작업(morning.ps1) · gate 화면이 같은 이름을 쓴다. */
  public static final String REANALYSIS_PREFIX = "재분석 ";

  /**
   * version 을 주면 재분석할 날(사용자 요청 2026-11-21: 개선한 버전이 예전 날짜에서도 나아졌는지 같은 날짜로 비교): 그 버전의
   * 예측(promptVersion 이 같거나 리플레이 이름이 "재분석 version")이 없는 날. 다른 버전 예측이 있어도 센다.
   */
  public List<LocalDate> missingDates(List<String> symbols, int lookback, String version) {
    java.util.TreeSet<LocalDate> out = new java.util.TreeSet<>();
    for (String symbol : symbols) {
      StockItem item = stockItemRepository.findBySymbol(symbol);
      if (item == null) {
        continue;
      }
      out.addAll(
          missing(
              stockPriceHistoryRepository
                  .findTop70ByStockItemIdOrderByTradeDateDesc(item.getId())
                  .stream()
                  .limit(lookback)
                  .map(StockPriceHistory::getTradeDate)
                  .toList(),
              stockPredictionRepository.findByStockItemId(item.getId()).stream()
                  .filter(p -> version == null || coversVersion(p, version))
                  .map(StockPrediction::getBaseDate)
                  .collect(Collectors.toSet()),
              Instant.now()));
    }
    return List.copyOf(out);
  }

  /** 기준일 하나의 분석 시점. */
  public record SlotDate(LocalDate baseDate, AnalysisSlot slot) {}

  /**
   * 지금 실행할 때의 기준일과 시점(사용자 결정 2026-11-27: 아무 때나 돌려도 그 시각까지의 자료로 다음 종가를 판단). 기준일은 마감된 마지막 거래일 - 장중에는
   * 시세 갱신이 오늘 행을 이미 써 두므로 15:40 전의 오늘 행은 건너뛴다.
   */
  public SlotDate currentAsOf(String symbol, Instant now) {
    StockItem item = stockItemRepository.findBySymbol(symbol);
    if (item == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "no stock item: " + symbol);
    }
    LocalDate today = now.atZone(PredictionMath.MARKET_ZONE_ID).toLocalDate();
    boolean closed =
        !now.isBefore(today.atTime(15, 40).atZone(PredictionMath.MARKET_ZONE_ID).toInstant());
    LocalDate base =
        stockPriceHistoryRepository
            .findTop70ByStockItemIdOrderByTradeDateDesc(item.getId())
            .stream()
            .map(StockPriceHistory::getTradeDate)
            .filter(d -> d.isBefore(today) || (closed && !d.isAfter(today)))
            .findFirst()
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.CONFLICT, "no price: " + symbol));
    return new SlotDate(base, AnalysisSlot.current(base, now));
  }

  /**
   * version 의 예측이 아직 없는 (기준일, 시점) - 최근 lookback 거래일, 최근 날짜부터, 하루에 네 시점 순서로(사용자 결정 2026-11-27). 실시간
   * 회차도 만든 시각의 시점을 덮는다. 그 시점 시각이 아직 안 왔으면 뺀다 - 08:30 시점은 다음 거래일 08:30 이 지나야(장전가가 있어야) 센다.
   */
  public List<SlotDate> missingSlots(List<String> symbols, int lookback, String version) {
    return missingSlots(symbols, lookback, version, Instant.now());
  }

  List<SlotDate> missingSlots(List<String> symbols, int lookback, String version, Instant now) {
    java.util.LinkedHashSet<SlotDate> out = new java.util.LinkedHashSet<>();
    for (String symbol : symbols) {
      StockItem item = stockItemRepository.findBySymbol(symbol);
      if (item == null) {
        continue;
      }
      List<StockPrediction> predictions =
          stockPredictionRepository.findByStockItemId(item.getId()).stream()
              .filter(p -> coversVersion(p, version))
              .toList();
      Map<UUID, StockPredictionGrade> grades = gradesOf(predictions);
      Set<SlotDate> covered =
          predictions.stream()
              .map(p -> {
                StockPredictionGrade g = grades.get(p.getId());
                return new SlotDate(
                    p.getBaseDate(),
                    AnalysisSlot.of(
                        p.getBaseDate(), p.getCreatedDate(), g == null ? null : g.isLate()));
              })
              .collect(Collectors.toSet());
      out.addAll(
          missingSlots(
              stockPriceHistoryRepository
                  .findTop70ByStockItemIdOrderByTradeDateDesc(item.getId())
                  .stream()
                  .limit(lookback)
                  .map(StockPriceHistory::getTradeDate)
                  .toList(),
              covered,
              now));
    }
    return List.copyOf(out);
  }

  static List<SlotDate> missingSlots(
      List<LocalDate> latestFirst, Set<SlotDate> covered, Instant now) {
    List<SlotDate> out = new ArrayList<>();
    for (LocalDate d : latestFirst) {
      for (AnalysisSlot s : AnalysisSlot.REPLAYABLE) {
        Instant ready =
            s == AnalysisSlot.PREMARKET
                ? KrxTradingDays.plusTradingDays(d, 1)
                    .atTime(8, 30)
                    .atZone(PredictionMath.MARKET_ZONE_ID)
                    .toInstant()
                : s.at(d);
        SlotDate sd = new SlotDate(d, s);
        if (ready.isBefore(now) && !covered.contains(sd)) {
          out.add(sd);
        }
      }
    }
    return out;
  }

  static boolean coversVersion(StockPrediction p, String version) {
    return version.equals(p.getPromptVersion())
        || (REANALYSIS_PREFIX + version).equals(p.getReplay());
  }

  /** 예측이 없고, 그 기준일의 아침 분석 시각(다음 날 08:00)이 이미 지난 날 - 장중에 쌓인 오늘 시세로 미래 시점 분석을 만들지 않는다. */
  static List<LocalDate> missing(
      List<LocalDate> tradeDates, Set<LocalDate> predicted, Instant now) {
    return tradeDates.stream()
        .filter(d -> !predicted.contains(d) && analyzedAt(d, true).isBefore(now))
        .sorted()
        .toList();
  }

  public record SubmitRequest(
      String modelId, String promptVersion, List<PredictionInput> predictions) {}

  /** runId: 이번 제출로 저장한 예측 묶음(분석 회차). */
  public record SubmitResult(UUID runId, int saved, List<String> rejected) {}

  /** regraded: 종가가 고쳐져 다시 매긴 채점 수. */
  public record GradeResult(int graded, int pending, int regraded) {}

  public record DeleteResult(int deleted, int keptGraded) {}

  public record TargetInput(String symbol, String name) {}

  public record TargetResult(int created, int tagged, int alreadyTagged) {}

  /**
   * 분석 대상 추가(사용자 요청 2026-11-11: 대상이 9 종목뿐이고 서로 같이 움직여 버전 비교의 표본이 작다). 없는 종목은 KRX 종목으로 만들고 analysis
   * 태그를 붙인다. 시세는 다음 시세 갱신이 2 년치를 채운다(KisStockPriceUpdateService).
   */
  @Transactional
  public TargetResult addTargets(List<TargetInput> inputs) {
    if (inputs == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "targets are required");
    }
    Set<UUID> tagged =
        stockItemTagRepository.findByTag(ANALYSIS_TAG).stream()
            .map(StockItemTag::getStockItemId)
            .collect(Collectors.toSet());
    int created = 0;
    int newlyTagged = 0;
    int already = 0;
    for (TargetInput in : inputs) {
      if (in == null || isBlank(in.symbol()) || isBlank(in.name())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "symbol and name are required");
      }
      StockItem item = stockItemRepository.findBySymbol(in.symbol().trim());
      if (item == null) {
        item = new StockItem();
        item.setMarket("KRX");
        item.setSymbol(in.symbol().trim());
        item.setName(in.name().trim());
        item = stockItemRepository.save(item);
        created++;
      }
      if (!tagged.add(item.getId())) {
        already++;
        continue;
      }
      StockItemTag tag = new StockItemTag();
      tag.setStockItemId(item.getId());
      tag.setTag(ANALYSIS_TAG);
      stockItemTagRepository.save(tag);
      newlyTagged++;
    }
    return new TargetResult(created, newlyTagged, already);
  }

  /** 현재 보유 종목 + analysis 태그 종목. 이름순. */
  public List<StockItem> findTargets() {
    Set<UUID> ids = new HashSet<>(tradeRepository.findCurrentlyHeldStockItemIds());
    stockItemTagRepository.findByTag(ANALYSIS_TAG).stream()
        .map(StockItemTag::getStockItemId)
        .forEach(ids::add);
    List<StockItem> items = new ArrayList<>();
    stockItemRepository.findAllById(ids).forEach(items::add);
    items.sort(Comparator.comparing(StockItem::getName));
    return items;
  }

  /** userId: KIS 키 주인(시장 상황을 KIS 로 가져온다). 없으면 시장 상황은 비고 unavailable 에 모두 적힌다. */
  public AnalysisInput buildInput(UUID userId) {
    return buildInput(userId, null);
  }

  /**
   * asOf: 리플레이 - 그 거래일 저녁(20:00 KST)에 분석했다면 보였을 것만으로 입력을 만든다(시세 · 분배 이력 · 뉴스 · 시장 상황). null 이면 지금.
   * 프롬프트 · 입력을 고친 뒤 실제 채점(1 ~ 5 거래일)을 기다리지 않고 지난 날들로 바로 비교하려는 것(사용자 요청 2026-11-10).
   */
  public AnalysisInput buildInput(UUID userId, LocalDate asOf) {
    return buildInput(userId, asOf, false);
  }

  /** morning: 리플레이 분석 시각을 기준일 다음 날 08:00 KST(아침 작업)로 - 간밤 미국 장과 그 사이 뉴스까지 보인다. */
  public AnalysisInput buildInput(UUID userId, LocalDate asOf, boolean morning) {
    return buildInput(userId, asOf, AnalysisSlot.ofMorning(morning), false);
  }

  /**
   * flows: 외국인 · 기관 수급을 붙인다. 기본은 끈다 - 리플레이(2026-11-11, 9 종목 23 거래일)에서 수급을 쓰게 한 v6 이 v3 보다 D+1 4.8%p
   * 낮았다. 대상을 늘린 뒤 다시 시험한다.
   */
  public AnalysisInput buildInput(UUID userId, LocalDate asOf, AnalysisSlot slot, boolean flows) {
    List<StockItem> targets = findTargets();
    Map<UUID, List<StockNews>> newsByItem = recentNewsByItem(asOf, slot);
    Map<UUID, List<String>> tagsByItem = tagsByItem(targets);
    List<AnalysisItem> items =
        targets.stream()
            .map(item ->
                buildItem(
                    item,
                    newsByItem.getOrDefault(item.getId(), List.of()),
                    tagsByItem.getOrDefault(item.getId(), List.of()),
                    asOf))
            .toList();
    return new AnalysisInput(
        Instant.now(),
        marketContextService.fetch(userId, asOf, slot),
        items,
        flows ? investorFlows(userId, targets, asOf) : Map.of());
  }

  private Map<String, InvestorFlowService.InvestorFlow> investorFlows(
      UUID userId, List<StockItem> targets, LocalDate asOf) {
    if (userId == null) {
      return Map.of();
    }
    OpenApiConfig config;
    try {
      config = kisAuthService.getValidConfig(userId);
    } catch (RuntimeException e) {
      // 예측 입력에서 수급이 통째로 빠진다 - 적지 않으면 그날 입력이 왜 얇은지 알 수 없다.
      log.warn("analysis input: investor flows skipped, KIS auth unavailable: {}", e.getMessage());
      return Map.of();
    }
    Map<String, InvestorFlowService.InvestorFlow> flows = new LinkedHashMap<>();
    for (StockItem item : targets) {
      InvestorFlowService.InvestorFlow flow =
          investorFlowService.fetch(config, item.getSymbol(), asOf);
      if (flow != null) {
        flows.put(item.getSymbol(), flow);
      }
      try {
        // shortcut: 초당 한도(EGW00201)를 피하려고 고정 간격만 둔다(MarketContextService 와 같다), 종목이 크게 늘면 재시도로 옮긴다.
        Thread.sleep(250);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
    }
    return flows;
  }

  /** 종목 태그(월배당 · 커버드콜 · 리츠 등) - ETF 의 기초자산을 가늠하는 단서. 분석 대상 표식(analysis)은 뺀다. */
  private Map<UUID, List<String>> tagsByItem(List<StockItem> items) {
    return stockItemTagRepository
        .findByStockItemIdIn(items.stream().map(StockItem::getId).toList())
        .stream()
        .filter(tag -> !ANALYSIS_TAG.equals(tag.getTag()))
        .collect(
            Collectors.groupingBy(
                StockItemTag::getStockItemId,
                Collectors.mapping(StockItemTag::getTag, Collectors.toList())));
  }

  private Map<UUID, List<StockNews>> recentNewsByItem() {
    return recentNewsByItem(null, AnalysisSlot.EVENING);
  }

  private Map<UUID, List<StockNews>> recentNewsByItem(LocalDate asOf, AnalysisSlot slot) {
    if (asOf == null) {
      Instant since = Instant.now().minus(NEWS_DAYS, ChronoUnit.DAYS);
      return stockNewsRepository.findByPublishedDateAfter(since).stream()
          .collect(Collectors.groupingBy(StockNews::getStockItemId));
    }
    Instant until = slot.at(asOf);
    return stockNewsRepository
        .findByPublishedDateBetween(until.minus(NEWS_DAYS, ChronoUnit.DAYS), until)
        .stream()
        .collect(Collectors.groupingBy(StockNews::getStockItemId));
  }

  /**
   * 리플레이의 분석 시각: 기준일 20:00 KST(장 마감 · 시세 갱신 뒤), morning 이면 기준일 다음 날 08:30 KST(장 전, NXT 장전가를 본 뒤 -
   * v10 부터. 그 전은 08:00).
   */
  static Instant analyzedAt(LocalDate asOf, boolean morning) {
    return AnalysisSlot.ofMorning(morning).at(asOf);
  }

  /**
   * 입력에 넣을 뉴스: 공시(DART)는 모두, 기사는 최신 NEWS_PER_ITEM 건, 합쳐서 최신순. 공시는 날짜만 있어 그날 00:00 으로 저장되므로 최신순 상한을
   * 같이 쓰면 하루 수십 건인 기사에 밀려 빠진다(2026-11-20).
   */
  static List<StockNews> pickNews(List<StockNews> news) {
    Comparator<StockNews> newest = Comparator.comparing(StockNews::getPublishedDate).reversed();
    return Stream.concat(
            news.stream().filter(n -> StockNews.SOURCE_DART.equals(n.getSource())),
            news.stream()
                .filter(n -> !StockNews.SOURCE_DART.equals(n.getSource()))
                .sorted(newest)
                .limit(NEWS_PER_ITEM))
        .sorted(newest)
        .toList();
  }

  private AnalysisItem buildItem(StockItem item, List<StockNews> news, List<String> tags) {
    return buildItem(item, news, tags, null);
  }

  private AnalysisItem buildItem(
      StockItem item, List<StockNews> news, List<String> tags, LocalDate asOf) {
    List<StockPriceHistory> rows =
        new ArrayList<>(
            asOf == null
                ? stockPriceHistoryRepository.findTop70ByStockItemIdOrderByTradeDateDesc(
                    item.getId())
                : stockPriceHistoryRepository
                    .findTop70ByStockItemIdAndTradeDateLessThanEqualOrderByTradeDateDesc(
                        item.getId(), asOf));
    Collections.reverse(rows);
    List<Bar> bars =
        rows.stream()
            .filter(row -> row.getClosePrice() != null)
            .map(row -> new Bar(row.getTradeDate(), row.getClosePrice(), row.getVolume()))
            .toList();
    Bar last = bars.isEmpty() ? null : bars.get(bars.size() - 1);
    List<NewsLine> newsLines =
        pickNews(news).stream()
            .map(n ->
                new NewsLine(
                    n.getSource(),
                    n.getTitle(),
                    // 대상 40 종목(2026-11-11)이면 요약 전문으로 입력이 12 만 자를 넘는다 - 판단에는 앞부분이면 된다.
                    n.getSummary() == null || n.getSummary().length() <= NEWS_SUMMARY_CHARS
                        ? n.getSummary()
                        : n.getSummary().substring(0, NEWS_SUMMARY_CHARS),
                    n.getUrl(),
                    n.getPublishedDate()))
            .toList();
    return new AnalysisItem(
        item.getSymbol(),
        item.getName(),
        last == null ? null : last.tradeDate(),
        last == null ? null : last.close(),
        tags,
        PredictionMath.indicators(bars),
        bars.stream().skip(Math.max(0, bars.size() - RECENT_CLOSES)).map(Bar::close).toList(),
        newsLines,
        PredictionMath.baseRates(bars, BASE_RATE_WINDOW),
        // 60 일 비율은 국면이 바뀌면 늦다(리플레이 2026-11-10: 9 월 하락 전환 때 60 일 UP 우세를 따라가 틀렸다) - 최근 20 일도 함께.
        PredictionMath.baseRates(bars, RECENT_BASE_RATE_WINDOW),
        last == null ? null : dividendOf(item, last));
  }

  // ---- 리플레이 채점(저장하지 않는다) ----

  public record EvalLine(
      String symbol,
      int horizonDays,
      String direction,
      int confidence,
      String actualDirection,
      BigDecimal actualChangePct,
      Boolean hit) {}

  /** pending: 만기 종가가 아직 없는 예측 수. */
  public record EvalResult(
      LocalDate baseDate, int pending, List<RateRow> byHorizon, List<EvalLine> lines) {}

  /**
   * 리플레이 예측을 지난 기준일 asOf 로 채점한다 - DB 에 넣지 않는다(실제 예측 · 적중률과 섞이지 않게). 채점 규칙 · 기준선은 실제 채점과 같다 (gradeOf
   * · rates).
   */
  public EvalResult evaluate(LocalDate asOf, SubmitRequest request) {
    if (asOf == null || request == null || request.predictions() == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "asOf, predictions are required");
    }
    Map<String, StockItem> targets =
        findTargets().stream()
            .collect(Collectors.toMap(StockItem::getSymbol, Function.identity(), (a, b) -> a));
    Map<String, AnalysisItem> built = new HashMap<>();
    List<Graded> graded = new ArrayList<>();
    List<EvalLine> lines = new ArrayList<>();
    int pending = 0;
    for (PredictionInput p : request.predictions()) {
      if (validate(p, targets) != null) {
        continue;
      }
      StockItem item = targets.get(p.symbol());
      AnalysisItem b =
          built.computeIfAbsent(p.symbol(), s -> buildItem(item, List.of(), List.of(), asOf));
      if (b.baseDate() == null) {
        continue;
      }
      List<StockPriceHistory> after =
          stockPriceHistoryRepository
              .findTop10ByStockItemIdAndTradeDateGreaterThanOrderByTradeDateAsc(
                  item.getId(), b.baseDate());
      if (after.size() < p.horizonDays()) {
        pending++;
        lines.add(
            new EvalLine(
                p.symbol(), p.horizonDays(), p.direction(), p.confidence(), null, null, null));
        continue;
      }
      StockPrediction prediction = new StockPrediction();
      prediction.setStockItemId(item.getId());
      prediction.setBaseDate(b.baseDate());
      prediction.setBasePrice(b.lastClose());
      prediction.setHorizonDays(p.horizonDays());
      prediction.setDirection(p.direction());
      prediction.setConfidence(p.confidence());
      prediction.setCreatedDate(analyzedAt(b.baseDate(), false));
      prediction.setInputSnapshot(Map.of("recentCloses", b.recentCloses()));
      StockPredictionGrade grade =
          gradeOf(
              prediction,
              after.get(p.horizonDays() - 1),
              after.get(0).getTradeDate(),
              stockPriceHistoryRepository
                  .findTop2ByStockItemIdAndTradeDateLessThanEqualOrderByTradeDateDesc(
                      item.getId(), b.baseDate()));
      graded.add(new Graded(prediction, grade));
      lines.add(
          new EvalLine(
              p.symbol(),
              p.horizonDays(),
              p.direction(),
              p.confidence(),
              grade.getActualDirection(),
              grade.getActualChangePct(),
              grade.isHit()));
    }
    return new EvalResult(asOf, pending, rates(graded, g -> "all"), lines);
  }

  static final int BASE_RATE_WINDOW = 60;
  static final int RECENT_BASE_RATE_WINDOW = 20;

  private DividendInfo dividendOf(StockItem item, Bar last) {
    List<MonthlyDividendPayout> payouts =
        monthlyDividendPayoutRepository.findByStockItemIdOrderByPayDateDescRecordDateDesc(
            item.getId());
    return dividendInfo(payouts, last);
  }

  static DividendInfo dividendInfo(List<MonthlyDividendPayout> payouts, Bar last) {
    MonthlyDividendPayout latest =
        payouts.stream()
            // 리플레이: 기준일 뒤의 지급 이력은 그때 알 수 없었다.
            .filter(p -> p.getRecordDate() != null && !p.getRecordDate().isAfter(last.tradeDate()))
            .max(Comparator.comparing(MonthlyDividendPayout::getRecordDate))
            .orElse(null);
    if (latest == null) {
      return null;
    }
    LocalDate next =
        PredictionMath.estimateNextRecordDate(latest.getRecordDate(), last.tradeDate().plusDays(1));
    BigDecimal amount = latest.getDividendAmountPerShare();
    return new DividendInfo(
        latest.getRecordDate(),
        amount,
        amount == null || last.close().signum() <= 0
            ? null
            : amount
                .multiply(BigDecimal.valueOf(100))
                .divide(last.close(), 2, RoundingMode.HALF_UP),
        next,
        next == null ? null : KrxTradingDays.exDividendDate(next));
  }

  @Transactional
  public SubmitResult submit(SubmitRequest request) {
    return submit(request, null, AnalysisSlot.EVENING, null);
  }

  /**
   * replay: 리플레이 실험 이름(사용자 요청 2026-11-15: 리플레이 회차도 화면에서 본다). 주면 asOf 기준일의 입력으로 저장하고, 분석 시각을 그 기준일의
   * 분석 시각 (analyzedAt)으로 맞춘 뒤 바로 채점한다 - 만기 종가가 이미 있다. 운영 회차와는 replay 열로 구분한다.
   */
  @Transactional
  public SubmitResult submit(
      SubmitRequest request, LocalDate asOf, AnalysisSlot slot, String replay) {
    // 실시간 회차도 asOf 를 준다(2026-11-27): 장중에는 시세 갱신이 오늘 행을 써 두어 asOf 없이는 기준일이 오늘이 된다. 만든 시각은 지금 그대로.
    if (replay != null && (asOf == null || replay.isBlank() || replay.length() > 50)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "replay(<=50) needs asOf");
    }
    if (request == null
        || isBlank(request.modelId())
        || request.modelId().length() > 100
        || isBlank(request.promptVersion())
        || request.promptVersion().length() > 50
        || request.predictions() == null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "modelId(<=100), promptVersion(<=50), predictions are required");
    }
    Map<String, StockItem> targets =
        findTargets().stream()
            .collect(Collectors.toMap(StockItem::getSymbol, Function.identity(), (a, b) -> a));
    Map<UUID, List<StockNews>> newsByItem = recentNewsByItem(asOf, slot);
    Map<UUID, List<String>> tagsByItem = tagsByItem(List.copyOf(targets.values()));
    Map<String, AnalysisItem> builtItems = new HashMap<>();

    // 분석 회차(사용자 결정 2026-11-10): 하루 몇 번이든 돌릴 때마다 따로 쌓고, 회차끼리 적중률을 비교해 개선을 판단한다.
    UUID runId = UUID.randomUUID();
    int saved = 0;
    List<String> rejected = new ArrayList<>();
    for (PredictionInput p : request.predictions()) {
      String reason = validate(p, targets);
      if (reason != null) {
        rejected.add(reason);
        continue;
      }
      StockItem item = targets.get(p.symbol());
      AnalysisItem built =
          builtItems.computeIfAbsent(
              p.symbol(),
              s ->
                  buildItem(
                      item,
                      newsByItem.getOrDefault(item.getId(), List.of()),
                      tagsByItem.getOrDefault(item.getId(), List.of()),
                      asOf));
      if (built.baseDate() == null) {
        rejected.add(p.symbol() + ": 시세 없음");
        continue;
      }
      StockPrediction prediction = new StockPrediction();
      prediction.setRunId(runId);
      prediction.setStockItemId(item.getId());
      prediction.setBaseDate(built.baseDate());
      prediction.setBasePrice(built.lastClose());
      prediction.setHorizonDays(p.horizonDays());
      prediction.setDirection(Direction.valueOf(p.direction()).name());
      prediction.setConfidence(p.confidence());
      prediction.setRationale(
          p.rationale() == null || p.rationale().length() <= 1000
              ? p.rationale()
              : p.rationale().substring(0, 1000));
      prediction.setModelId(request.modelId());
      prediction.setPromptVersion(request.promptVersion());
      prediction.setReplay(replay);
      @SuppressWarnings("unchecked")
      Map<String, Object> snapshot = new HashMap<>(jsonMapper.convertValue(built, Map.class));
      // 예측이 본 시장 상황도 함께 남긴다(같은 기준일 · 시점으로 방금 돌려준 입력). 리플레이는 그 시점 시장이 아니라 뺀다.
      if (replay == null) {
        snapshot.put(
            "market",
            jsonMapper.convertValue(marketContextService.lastFetched(asOf, slot), Map.class));
      }
      prediction.setInputSnapshot(snapshot);
      stockPredictionRepository.save(prediction);
      saved++;
    }
    if (replay != null && saved > 0) {
      stockPredictionRepository.updateCreatedDateByRunId(runId, slot.at(asOf));
      grade();
    }
    return new SubmitResult(saved == 0 ? null : runId, saved, rejected);
  }

  static String validate(PredictionInput p, Map<String, StockItem> targets) {
    if (p == null || p.symbol() == null) {
      return "symbol 없음";
    }
    if (!targets.containsKey(p.symbol())) {
      return p.symbol() + ": 분석 대상이 아님";
    }
    if (p.horizonDays() == null || (p.horizonDays() != 1 && p.horizonDays() != 5)) {
      return p.symbol() + ": horizonDays 는 1 또는 5";
    }
    if (p.direction() == null
        || java.util.Arrays.stream(Direction.values())
            .noneMatch(d -> d.name().equals(p.direction()))) {
      return p.symbol() + ": direction 은 UP/DOWN/FLAT";
    }
    if (p.confidence() == null || p.confidence() < 0 || p.confidence() > 100) {
      return p.symbol() + ": confidence 는 0~100";
    }
    return null;
  }

  /**
   * 기준일의 채점 전 예측을 지운다. 다시 예측하려면 PC 에서 아침 작업을 돌린다 - 예측은 그때 DB 의 마지막 종가 날짜로 정해지므로 지난 기준일은 다시 만들어지지
   * 않는다(만들어도 늦은 예측이라 통계에서 빠진다).
   */
  public DeleteResult deleteUngraded(LocalDate baseDate) {
    int kept = stockPredictionRepository.countGradedByBaseDate(baseDate);
    return new DeleteResult(stockPredictionRepository.deleteUngradedByBaseDate(baseDate), kept);
  }

  /** 다시 매기는 기간(만기일 기준 최근 일수): 시세 갱신이 다시 받는 최근 7 일(KisStockPriceUpdateService) 보다 조금 길게. */
  public static final int REGRADE_DAYS = KisStockPriceUpdateService.RECENT_REFRESH_DAYS + 3;

  /** 만기 종가가 들어온 예측을 채점하고, 최근 regradeDays 일 안의 채점은 종가가 바뀌었으면 다시 매긴다. */
  public GradeResult grade(int regradeDays) {
    GradeResult result = grade();
    int regraded = 0;
    LocalDate since = LocalDate.now(PredictionMath.MARKET_ZONE_ID).minusDays(regradeDays);
    List<StockPredictionGrade> recent =
        stockPredictionGradeRepository.findByTargetDateGreaterThanEqual(since);
    Map<UUID, StockPrediction> byId = new HashMap<>();
    stockPredictionRepository
        .findAllById(recent.stream().map(StockPredictionGrade::getPredictionId).toList())
        .forEach(p -> byId.put(p.getId(), p));
    for (StockPredictionGrade g : recent) {
      StockPrediction p = byId.get(g.getPredictionId());
      if (p != null && regrade(g, p)) {
        regraded++;
      }
    }
    return new GradeResult(result.graded(), result.pending(), regraded);
  }

  /**
   * 저녁 채점은 NXT 가 섞인 종가(KIS J 일봉이 장 마감 뒤 주는 값)로 매겨졌을 수 있다 - 시세가 KRX 종가로 고쳐지면 기준가 · 결과를 다시
   * 매긴다(2026-11-21, 11-20 을 N 으로 채점했는데 KRX 종가는 N). 늦은 예측 여부는 그대로 둔다.
   */
  private boolean regrade(StockPredictionGrade g, StockPrediction p) {
    StockPriceHistory target =
        stockPriceHistoryRepository
            .findTop2ByStockItemIdAndTradeDateLessThanEqualOrderByTradeDateDesc(
                p.getStockItemId(), g.getTargetDate())
            .stream()
            .findFirst()
            .filter(h -> h.getTradeDate().equals(g.getTargetDate()))
            .orElse(null);
    List<StockPriceHistory> baseAndPrev =
        stockPriceHistoryRepository
            .findTop2ByStockItemIdAndTradeDateLessThanEqualOrderByTradeDateDesc(
                p.getStockItemId(), p.getBaseDate());
    if (target == null || baseAndPrev.isEmpty()) {
      return false;
    }
    BigDecimal baseClose =
        baseAndPrev.get(0).getTradeDate().equals(p.getBaseDate())
            ? baseAndPrev.get(0).getClosePrice()
            : p.getBasePrice();
    if (target.getClosePrice().compareTo(g.getActualClose()) == 0
        && baseClose.compareTo(p.getBasePrice()) == 0) {
      return false;
    }
    if (baseClose.compareTo(p.getBasePrice()) != 0) {
      p.setBasePrice(baseClose);
      stockPredictionRepository.save(p);
    }
    StockPredictionGrade fresh = gradeOf(p, target, g.getTargetDate(), baseAndPrev);
    g.setActualClose(fresh.getActualClose());
    g.setActualChangePct(fresh.getActualChangePct());
    g.setActualDirection(fresh.getActualDirection());
    g.setHit(fresh.isHit());
    g.setAlwaysUpHit(fresh.isAlwaysUpHit());
    g.setPrevDirectionHit(fresh.getPrevDirectionHit());
    stockPredictionGradeRepository.save(g);
    return true;
  }

  /** 만기 종가가 들어온 예측을 채점한다. 이미 채점한 것은 건드리지 않는다. */
  public GradeResult grade() {
    int graded = 0;
    int pending = 0;
    for (StockPrediction p : stockPredictionRepository.findUngraded()) {
      List<StockPriceHistory> after =
          stockPriceHistoryRepository
              .findTop10ByStockItemIdAndTradeDateGreaterThanOrderByTradeDateAsc(
                  p.getStockItemId(), p.getBaseDate());
      if (after.size() < p.getHorizonDays()) {
        pending++;
        continue;
      }
      StockPriceHistory target = after.get(p.getHorizonDays() - 1);
      List<StockPriceHistory> baseAndPrev =
          stockPriceHistoryRepository
              .findTop2ByStockItemIdAndTradeDateLessThanEqualOrderByTradeDateDesc(
                  p.getStockItemId(), p.getBaseDate());
      stockPredictionGradeRepository.save(
          gradeOf(p, target, after.get(0).getTradeDate(), baseAndPrev));
      graded++;
    }
    return new GradeResult(graded, pending, 0);
  }

  // shortcut: 기준가는 예측 때의 수정 종가다 - 그 사이 분할 · 병합으로 수정 종가가 다시 매겨지면 변화율이 틀린다. 드물어서 그대로 둔다.
  static StockPredictionGrade gradeOf(
      StockPrediction p,
      StockPriceHistory target,
      LocalDate firstTradingDayAfterBase,
      List<StockPriceHistory> baseAndPrev) {
    BigDecimal band = PredictionMath.flatBandPct(p.getHorizonDays());
    BigDecimal change = PredictionMath.changePct(p.getBasePrice(), target.getClosePrice());
    Direction actual = PredictionMath.classify(change, band);

    Boolean prevDirectionHit = null;
    if (baseAndPrev.size() == 2) {
      BigDecimal prevChange =
          PredictionMath.changePct(
              baseAndPrev.get(1).getClosePrice(), baseAndPrev.get(0).getClosePrice());
      if (prevChange != null) {
        prevDirectionHit =
            PredictionMath.classify(prevChange, PredictionMath.flatBandPct(1)) == actual;
      }
    }

    StockPredictionGrade grade = new StockPredictionGrade();
    grade.setPredictionId(p.getId());
    grade.setTargetDate(target.getTradeDate());
    grade.setActualClose(target.getClosePrice());
    grade.setActualChangePct(change);
    grade.setActualDirection(actual.name());
    grade.setHit(actual.name().equals(p.getDirection()));
    grade.setLate(PredictionMath.isLate(p.getCreatedDate(), firstTradingDayAfterBase));
    grade.setAlwaysUpHit(actual == Direction.UP);
    grade.setPrevDirectionHit(prevDirectionHit);
    return grade;
  }

  // ---- 적중률 ----

  /**
   * 기준선(사용자 요청 2026-11-10: 적중률은 단순 규칙보다 높아야 의미가 있다).
   *
   * <ul>
   *   <li>alwaysUp: 항상 UP
   *   <li>trend: 직전 같은 기간(D+1 은 전일, D+5 는 직전 5 거래일) 방향이 이어진다 - 입력 기록의 recentCloses 로 계산
   *   <li>majority: 그 묶음에서 실제로 가장 많이 나온 방향 하나만 찍었을 때(사후에 정해지므로 단순 규칙의 상한)
   *   <li>edge: 적중률 - 세 기준선 중 가장 높은 것(%p). 0 이하면 단순 규칙보다 나을 게 없다.
   * </ul>
   */
  public record RateRow(
      String group,
      int horizonDays,
      int graded,
      BigDecimal hitRatePct,
      BigDecimal alwaysUpRatePct,
      BigDecimal trendRatePct,
      BigDecimal majorityRatePct,
      BigDecimal edgePct,
      int reanalysisGraded) {}

  public record Summary(
      int predictions,
      int pending,
      int late,
      List<RateRow> byHorizon,
      List<RateRow> byConfidence,
      List<RateRow> byPromptVersion,
      List<RateRow> byRun,
      List<RateRow> byNightMove,
      List<ShadowRow> premarketShadow) {}

  /**
   * 장전가 그림자 집계 한 줄(사용자 요청 2026-11-21). period: OOS(PREMARKET_SHADOW_FROM 부터, 규칙을 정한 뒤의 새 날짜) · IN(그
   * 전, 리플레이에서 본 구간). band: all 또는 nightBand. days · hit: 장전가 방향 예측이 채점된 날과 적중. paired*: 그중 운영 D+1
   * 예측도 있는 날만 나란히 센 장전가 · 운영 적중.
   */
  public record ShadowRow(
      String period,
      String band,
      int days,
      int hit,
      int pairedDays,
      int pairedHit,
      int pairedSystemHit) {}

  /** 그림자 집계의 표본 밖 시작일: 장전가 결과를 기록한 2026-11-21 뒤 첫 거래일. */
  static final LocalDate PREMARKET_SHADOW_FROM = LocalDate.of(2026, 11, 24);

  /** 빠진 날 채움 회차의 리플레이 이름(morning.ps1 $CatchUpLabel) - 운영 회차로 센다. */
  static final String CATCH_UP_LABEL = "누락채움";

  public record RecentPrediction(
      String symbol,
      String name,
      LocalDate baseDate,
      int horizonDays,
      String direction,
      int confidence,
      String rationale,
      BigDecimal basePrice,
      String promptVersion,
      String replay,
      Instant createdDate,
      int runSeq,
      LocalDate targetDate,
      BigDecimal actualChangePct,
      String actualDirection,
      Boolean hit,
      Boolean late,
      AnalysisSlot slot) {}

  record Graded(StockPrediction prediction, StockPredictionGrade grade) {}

  /**
   * 늦은 예측은 뺀다(장중 정보가 섞여 적중률을 부풀린다). symbol 을 주면 그 종목 예측만으로 센다(사용자 요청 2026-11-15: 한 종목을 검색하면 화면 통계도
   * 그 종목 기준).
   */
  public Summary summary(String symbol) {
    List<StockPrediction> all =
        StreamSupport.stream(stockPredictionRepository.findAll().spliterator(), false).toList();
    List<StockPrediction> predictions = ofSymbol(all, symbol);
    Map<UUID, StockPredictionGrade> grades = gradesOf(predictions);
    List<Graded> onTime =
        predictions.stream()
            .filter(p -> grades.containsKey(p.getId()) && !grades.get(p.getId()).isLate())
            .map(p -> new Graded(p, grades.get(p.getId())))
            .toList();
    int late = (int) grades.values().stream().filter(StockPredictionGrade::isLate).count();
    // 회차 순번은 종목과 무관하게 그날 전체 기준(종목을 골라도 회차 이름이 바뀌지 않게).
    Map<UUID, Integer> runSeqs = runSeqs(all);

    return new Summary(
        predictions.size(),
        predictions.size() - grades.size(),
        late,
        rates(onTime, g -> "all"),
        rates(onTime, g -> confidenceBucket(g.prediction().getConfidence())),
        rates(onTime, g -> versionLabel(g.prediction())),
        rates(
            predictions.stream()
                .filter(p -> grades.containsKey(p.getId()))
                .map(p -> new Graded(p, grades.get(p.getId())))
                .toList(),
            g -> runLabel(g, runSeqs.getOrDefault(runKey(g.prediction()), 0))),
        byNightMove(onTime),
        premarketShadow(symbol, onTime));
  }

  /**
   * 장전가 그림자 집계: NXT 08:49 가격(StockMarketDaily NXT_PRE_종목)이 기준일 종가보다 높으면 UP, 낮으면 DOWN 으로 D+1 을 예측한 셈
   * 치고 운영과 같은 규칙(±0.5% 보합)으로 채점한다. 예측을 저장하지 않으니 운영 · 프롬프트 버전에 영향이 없다.
   */
  private List<ShadowRow> premarketShadow(String symbol, List<Graded> onTime) {
    StockItem item = symbol == null ? null : stockItemRepository.findBySymbol(symbol);
    if (item == null) {
      return List.of();
    }
    LocalDate to = LocalDate.now(PredictionMath.MARKET_ZONE_ID);
    Map<LocalDate, BigDecimal> premarket = new java.util.HashMap<>();
    stockMarketDailyRepository
        .findByCodeAndTradeDateBetweenOrderByTradeDate(
            net.luversof.api.stock.domain.StockMarketDaily.premarketCode(symbol),
            LocalDate.of(2025, 1, 1),
            to)
        .forEach(r -> premarket.put(r.getTradeDate(), r.getClosePrice()));
    if (premarket.isEmpty()) {
      return List.of();
    }
    LocalDate from = premarket.keySet().stream().min(Comparator.naturalOrder()).get().minusDays(14);
    java.util.TreeMap<LocalDate, BigDecimal> closes = new java.util.TreeMap<>();
    stockPriceHistoryRepository
        .findByStockItemIdAndTradeDateBetween(item.getId(), from, to)
        .forEach(h -> closes.put(h.getTradeDate(), h.getClosePrice()));
    // 기준일마다 운영 D+1 예측 하나: 운영 회차 우선, 같으면 나중 것(일자별 적중 표와 같은 고르기).
    Map<LocalDate, Boolean> systemHits = new java.util.HashMap<>();
    onTime.stream()
        .filter(g -> g.prediction().getHorizonDays() == 1)
        .filter(g -> isOperational(g.prediction()))
        .sorted(
            Comparator.comparing((Graded g) -> g.prediction().getReplay() == null)
                .thenComparing(
                    g -> g.prediction().getCreatedDate(),
                    Comparator.nullsFirst(Comparator.naturalOrder())))
        .forEach(g -> systemHits.put(g.prediction().getBaseDate(), g.grade().isHit()));
    return shadowRows(closes, premarket, nightMoves(from, to), systemHits);
  }

  /** 운영 회차: 리플레이 아님, 빠진 날 채움, 재분석. 실험 리플레이는 뺀다. */
  static boolean isOperational(StockPrediction p) {
    return p.getReplay() == null || CATCH_UP_LABEL.equals(p.getReplay()) || isReanalysis(p);
  }

  /**
   * closes: 거래일 종가, premarket: 거래일 T 의 장전 가격, moves: 기준일의 야간선물 변동, systemHits: 기준일의 운영 D+1 적중. T 의
   * 기준일은 그 앞 거래일이고, T 종가가 아직 없으면 채점하지 않는다.
   */
  static List<ShadowRow> shadowRows(
      java.util.NavigableMap<LocalDate, BigDecimal> closes,
      Map<LocalDate, BigDecimal> premarket,
      Map<LocalDate, BigDecimal> moves,
      Map<LocalDate, Boolean> systemHits) {
    Map<List<String>, int[]> counts =
        new java.util.TreeMap<>(
            Comparator.comparing((List<String> k) -> k.get(0).equals("OOS") ? 0 : 1)
                .thenComparing(k -> k.get(1).equals("all") ? "" : k.get(1)));
    premarket.forEach((t, price) -> {
      LocalDate base = closes.lowerKey(t);
      if (base == null || !closes.containsKey(t)) {
        return;
      }
      BigDecimal baseClose = closes.get(base);
      BigDecimal gap = PredictionMath.changePct(baseClose, price);
      BigDecimal actual = PredictionMath.changePct(baseClose, closes.get(t));
      if (gap == null || actual == null) {
        return;
      }
      String predicted = gap.signum() > 0 ? "UP" : gap.signum() < 0 ? "DOWN" : "FLAT";
      boolean hit =
          predicted.equals(PredictionMath.classify(actual, PredictionMath.flatBandPct(1)).name());
      Boolean system = systemHits.get(base);
      String period = t.isBefore(PREMARKET_SHADOW_FROM) ? "IN" : "OOS";
      for (String band : List.of("all", nightBand(moves.get(base)))) {
        int[] c = counts.computeIfAbsent(List.of(period, band), k -> new int[5]);
        c[0]++;
        c[1] += hit ? 1 : 0;
        if (system != null) {
          c[2]++;
          c[3] += hit ? 1 : 0;
          c[4] += system ? 1 : 0;
        }
      }
    });
    List<ShadowRow> rows = new ArrayList<>();
    counts.forEach(
        (k, c) -> rows.add(new ShadowRow(k.get(0), k.get(1), c[0], c[1], c[2], c[3], c[4])));
    return rows;
  }

  /**
   * 야간선물 변동 구간별 적중률(사용자 요청 2026-11-21): 리플레이에서 0.5% 미만인 날만 적중률이 50% 아래였다(v9 245 일, 38.7%). 운영 ·
   * 재분석에서도 그런지 본다. 변동 = 기준일 야간 종가 / 같은 날 주간 종가 - 아침 분석 입력의 K200NF change1dPct 와 같다.
   */
  private List<RateRow> byNightMove(List<Graded> graded) {
    if (graded.isEmpty()) {
      return List.of();
    }
    LocalDate from =
        graded.stream().map(g -> g.prediction().getBaseDate()).min(Comparator.naturalOrder()).get();
    LocalDate to =
        graded.stream().map(g -> g.prediction().getBaseDate()).max(Comparator.naturalOrder()).get();
    Map<LocalDate, BigDecimal> moves = nightMoves(from, to);
    return rates(graded, g -> nightBand(moves.get(g.prediction().getBaseDate())));
  }

  /** 날짜별 야간선물 변동(%) = 그날 야간 종가 / 같은 날 주간 종가. */
  private Map<LocalDate, BigDecimal> nightMoves(LocalDate from, LocalDate to) {
    Map<LocalDate, BigDecimal> days = new java.util.HashMap<>();
    stockMarketDailyRepository
        .findByCodeAndTradeDateBetweenOrderByTradeDate(
            net.luversof.api.stock.domain.StockMarketDaily.K200F_DAY, from, to)
        .forEach(d -> days.put(d.getTradeDate(), d.getClosePrice()));
    Map<LocalDate, BigDecimal> moves = new java.util.HashMap<>();
    stockMarketDailyRepository
        .findByCodeAndTradeDateBetweenOrderByTradeDate(
            net.luversof.api.stock.domain.StockMarketDaily.K200F_NIGHT, from, to)
        .forEach(n -> {
          BigDecimal day = days.get(n.getTradeDate());
          if (day != null) {
            moves.put(n.getTradeDate(), PredictionMath.changePct(day, n.getClosePrice()));
          }
        });
    return moves;
  }

  /** 구간 이름은 글자 순으로 정렬돼도 작은 변동부터 오게 짓는다. 야간 종가가 없는 날은 n/a. */
  static String nightBand(BigDecimal changePct) {
    if (changePct == null) {
      return "n/a";
    }
    BigDecimal abs = changePct.abs();
    if (abs.compareTo(RULE_MIN_NIGHT_PCT) < 0) {
      return "0.0~0.5%";
    }
    return abs.compareTo(NIGHT_BIG_PCT) < 0 ? "0.5~1.5%" : "1.5%~";
  }

  private static final java.time.format.DateTimeFormatter RUN_DATE =
      java.time.format.DateTimeFormatter.ofPattern("MM-dd").withZone(PredictionMath.MARKET_ZONE_ID);
  private static final java.time.format.DateTimeFormatter RUN_TIME =
      java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(PredictionMath.MARKET_ZONE_ID);

  /**
   * 버전별 적중률의 행 이름. 아침 작업(기준일 다음 날 장 전, 간밤 미국 장을 본 뒤)은 "@am" 을 붙여 저녁 작업과 따로 센다 - 리플레이(2026-11-11)에서
   * 같은 프롬프트라도 아침이 D+1 을 5.8%p 더 맞혀, 섞으면 버전끼리 비교가 아침 · 저녁 비율에 휘둘린다. replay.py 의 버전 표기와 같다.
   */
  static String versionLabel(StockPrediction p) {
    boolean morning =
        p.getCreatedDate() != null
            && p.getBaseDate() != null
            && LocalDate.ofInstant(p.getCreatedDate(), PredictionMath.MARKET_ZONE_ID)
                .isAfter(p.getBaseDate());
    // 재분석은 그 버전의 운영 결과와 합쳐 센다(사용자 결정 2026-11-21) - 규칙 날의 재분석(promptVersion rule)도 그 버전으로.
    if (isReanalysis(p)) {
      return p.getReplay().substring(REANALYSIS_PREFIX.length()) + (morning ? "@am" : "");
    }
    return p.getPromptVersion() + (morning ? "@am" : "") + replaySuffix(p);
  }

  static boolean isReanalysis(StockPrediction p) {
    return p.getReplay() != null && p.getReplay().startsWith(REANALYSIS_PREFIX);
  }

  /** 리플레이 회차 표시(운영 회차와 섞이지 않게 버전 · 회차 이름 뒤에 붙인다). */
  static String replaySuffix(StockPrediction p) {
    return p.getReplay() == null ? "" : " 리플레이 " + p.getReplay();
  }

  /**
   * 회차 이름: 분석 날짜(KST) · 그날 몇 번째 분석인지 · 시각 · 프롬프트 버전(예: 11-10 #2 20:18 v2). 장중(기준일 다음 거래일 09:00 이후)에
   * 돌린 회차는 장중 정보가 섞여 표시만 하고 다른 표에서는 뺀다.
   */
  static String runLabel(Graded g, int seq) {
    StockPrediction p = g.prediction();
    if (p.getCreatedDate() == null) {
      return "? " + p.getPromptVersion();
    }
    if (p.getReplay() != null) {
      // 리플레이는 기준일마다 회차가 하나씩이라 날짜별로 나누면 수백 줄이 된다 - 실험 하나를 한 줄로 묶는다.
      return versionLabel(p) + (g.grade().isLate() ? " (late)" : "");
    }
    return RUN_DATE.format(p.getCreatedDate())
        + " #"
        + seq
        + " "
        + RUN_TIME.format(p.getCreatedDate())
        + " "
        + p.getPromptVersion()
        + (g.grade().isLate() ? " (late)" : "");
  }

  /** 회차 키. runId 가 없는 행(회차 기능 전 앱이 넣은 것)은 schema-alter 의 채우기와 같은 기준(모델 · 버전 · 분)으로 묶는다. */
  static UUID runKey(StockPrediction p) {
    if (p.getRunId() != null) {
      return p.getRunId();
    }
    String minute =
        p.getCreatedDate() == null
            ? ""
            : p.getCreatedDate().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString();
    return UUID.nameUUIDFromBytes(
        (p.getModelId() + "|" + p.getPromptVersion() + "|" + minute)
            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  /** 회차 키 -> 분석 날짜(KST)에서 몇 번째 분석인지(1 부터, 회차의 첫 저장 시각 순). */
  static Map<UUID, Integer> runSeqs(List<StockPrediction> predictions) {
    Map<UUID, Instant> started = new HashMap<>();
    for (StockPrediction p : predictions) {
      if (p.getCreatedDate() != null) {
        started.merge(runKey(p), p.getCreatedDate(), (a, b) -> a.isBefore(b) ? a : b);
      }
    }
    Map<UUID, Integer> seqs = new HashMap<>();
    started.entrySet().stream()
        .collect(
            Collectors.groupingBy(
                e -> e.getValue().atZone(PredictionMath.MARKET_ZONE_ID).toLocalDate()))
        .values()
        .forEach(runs -> {
          List<Map.Entry<UUID, Instant>> sorted =
              runs.stream().sorted(Map.Entry.comparingByValue()).toList();
          for (int i = 0; i < sorted.size(); i++) {
            seqs.put(sorted.get(i).getKey(), i + 1);
          }
        });
    return seqs;
  }

  /**
   * 예측이 실제로 쓰는 범위로 나눈다(리플레이 2026-11-11: confidence 는 거의 30 ~ 70 이고, 60 이상이 D+1 69% · D+5 56% 로 가장 잘
   * 맞았다 - 믿고 볼 신호는 60+ 줄이다).
   */
  static String confidenceBucket(int confidence) {
    if (confidence >= 60) {
      return "60-100";
    }
    if (confidence >= 50) {
      return "50-59";
    }
    if (confidence >= 40) {
      return "40-49";
    }
    return "0-39";
  }

  private static List<RateRow> rates(List<Graded> graded, Function<Graded, String> groupOf) {
    Map<String, Map<Integer, List<Graded>>> grouped =
        graded.stream()
            .collect(
                Collectors.groupingBy(
                    groupOf,
                    java.util.TreeMap::new,
                    Collectors.groupingBy(
                        g -> g.prediction().getHorizonDays(),
                        java.util.TreeMap::new,
                        Collectors.toList())));
    List<RateRow> rows = new ArrayList<>();
    grouped.forEach((group, byHorizon) ->
        byHorizon.forEach((horizon, list) -> {
          List<Graded> withTrend = list.stream().filter(g -> trendHit(g) != null).toList();
          BigDecimal hit = ratePct(list, g -> g.grade().isHit());
          BigDecimal alwaysUp = ratePct(list, g -> g.grade().isAlwaysUpHit());
          BigDecimal trend = ratePct(withTrend, StockAnalysisService::trendHit);
          BigDecimal majority = majorityRatePct(list);
          BigDecimal best =
              java.util.stream.Stream.of(alwaysUp, trend, majority)
                  .filter(java.util.Objects::nonNull)
                  .max(Comparator.naturalOrder())
                  .orElse(null);
          rows.add(
              new RateRow(
                  group,
                  horizon,
                  list.size(),
                  hit,
                  alwaysUp,
                  trend,
                  majority,
                  hit == null || best == null ? null : hit.subtract(best),
                  (int) list.stream().filter(g -> isReanalysis(g.prediction())).count()));
        }));
    return rows;
  }

  /** 직전 같은 기간의 방향이 이어졌는가. 입력 기록이 없으면 D+1 만 채점 때 남긴 전일 방향으로 대신한다. */
  static Boolean trendHit(Graded g) {
    int horizon = g.prediction().getHorizonDays();
    Map<String, Object> snapshot = g.prediction().getInputSnapshot();
    Object raw = snapshot == null ? null : snapshot.get("recentCloses");
    if (raw instanceof List<?> closes && closes.size() > horizon) {
      BigDecimal from = decimal(closes.get(closes.size() - 1 - horizon));
      BigDecimal to = decimal(closes.get(closes.size() - 1));
      BigDecimal change = PredictionMath.changePct(from, to);
      if (change != null) {
        return PredictionMath.classify(change, PredictionMath.flatBandPct(horizon))
            .name()
            .equals(g.grade().getActualDirection());
      }
    }
    return horizon == 1 ? g.grade().getPrevDirectionHit() : null;
  }

  private static BigDecimal decimal(Object value) {
    return value == null ? null : new BigDecimal(String.valueOf(value));
  }

  static BigDecimal majorityRatePct(List<Graded> list) {
    if (list.isEmpty()) {
      return null;
    }
    long top =
        list.stream()
            .collect(
                Collectors.groupingBy(g -> g.grade().getActualDirection(), Collectors.counting()))
            .values()
            .stream()
            .max(Long::compare)
            .orElse(0L);
    return BigDecimal.valueOf(top * 100)
        .divide(BigDecimal.valueOf(list.size()), 1, RoundingMode.HALF_UP);
  }

  static <T> BigDecimal ratePct(List<T> list, Predicate<T> hit) {
    if (list.isEmpty()) {
      return null;
    }
    long hits = list.stream().filter(hit).count();
    return BigDecimal.valueOf(hits * 100)
        .divide(BigDecimal.valueOf(list.size()), 1, RoundingMode.HALF_UP);
  }

  public List<RecentPrediction> recent(int days) {
    LocalDate since = LocalDate.now(PredictionMath.MARKET_ZONE_ID).minusDays(days);
    List<StockPrediction> predictions =
        stockPredictionRepository.findByBaseDateGreaterThanEqual(since);
    return toRows(predictions, gradesOf(predictions)).stream()
        .sorted(
            Comparator.comparing(
                    RecentPrediction::createdDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(r -> r.name() == null ? "" : r.name())
                .thenComparingInt(RecentPrediction::horizonDays))
        .toList();
  }

  /** 한 종목의 일자별 예측과 버전별 적중률(사용자 요청 2026-11-15). 리플레이 회차도 버전 이름으로 구분해 함께 센다. */
  public record SymbolHistory(
      String symbol, String name, List<RateRow> byVersion, List<RecentPrediction> predictions) {}

  public SymbolHistory history(String symbol) {
    StockItem item = symbol == null ? null : stockItemRepository.findBySymbol(symbol);
    if (item == null) {
      return new SymbolHistory(symbol, null, List.of(), List.of());
    }
    List<StockPrediction> predictions = stockPredictionRepository.findByStockItemId(item.getId());
    Map<UUID, StockPredictionGrade> grades = gradesOf(predictions);
    List<Graded> onTime =
        predictions.stream()
            .filter(p -> grades.containsKey(p.getId()) && !grades.get(p.getId()).isLate())
            .map(p -> new Graded(p, grades.get(p.getId())))
            .toList();
    List<RecentPrediction> rows =
        toRows(predictions, grades).stream()
            .sorted(
                Comparator.comparing(RecentPrediction::baseDate, Comparator.reverseOrder())
                    .thenComparing(
                        RecentPrediction::createdDate,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparingInt(RecentPrediction::horizonDays))
            .toList();
    return new SymbolHistory(
        item.getSymbol(), item.getName(), rates(onTime, g -> versionLabel(g.prediction())), rows);
  }

  private List<RecentPrediction> toRows(
      List<StockPrediction> predictions, Map<UUID, StockPredictionGrade> grades) {
    // shortcut: 그날 몇 번째인지 세려고 전체 예측을 읽는다(하루 수십 건 규모), 수만 건을 넘으면 회차 표를 따로 둔다.
    Map<UUID, Integer> runSeqs =
        runSeqs(
            StreamSupport.stream(stockPredictionRepository.findAll().spliterator(), false)
                .toList());
    Map<UUID, StockItem> items = new LinkedHashMap<>();
    stockItemRepository
        .findAllById(
            predictions.stream().map(StockPrediction::getStockItemId).collect(Collectors.toSet()))
        .forEach(item -> items.put(item.getId(), item));
    return predictions.stream()
        .map(p -> {
          StockItem item = items.get(p.getStockItemId());
          StockPredictionGrade g = grades.get(p.getId());
          return new RecentPrediction(
              item == null ? null : item.getSymbol(),
              item == null ? null : item.getName(),
              p.getBaseDate(),
              p.getHorizonDays(),
              p.getDirection(),
              p.getConfidence(),
              p.getRationale(),
              p.getBasePrice(),
              p.getPromptVersion(),
              p.getReplay(),
              p.getCreatedDate(),
              runSeqs.getOrDefault(runKey(p), 0),
              g == null ? null : g.getTargetDate(),
              g == null ? null : g.getActualChangePct(),
              g == null ? null : g.getActualDirection(),
              g == null ? null : g.isHit(),
              g == null ? null : g.isLate(),
              AnalysisSlot.of(p.getBaseDate(), p.getCreatedDate(), g == null ? null : g.isLate()));
        })
        .toList();
  }

  // ---- 회차 비교 ----

  /** 회차 하나의 요약. flatPct: 예측 중 FLAT 비율 - 방향을 정하지 않고 피하는 정도. replay: 리플레이 실험 이름(운영 회차는 null). */
  public record RunInfo(
      UUID runId,
      int seq,
      Instant createdDate,
      String promptVersion,
      String modelId,
      String replay,
      int predictions,
      int graded,
      BigDecimal hitRatePct,
      BigDecimal flatPct) {}

  /** 한 회차의 한 종목 · 기간 예측. 채점 전이면 hit · actual* 은 null. */
  public record RunCell(
      String direction,
      int confidence,
      String rationale,
      LocalDate baseDate,
      Boolean hit,
      String actualDirection,
      BigDecimal actualChangePct) {}

  /** cells: runId(문자열) -> 예측. disagree: 그 행을 예측한 회차들의 방향이 하나가 아니다. */
  public record RunRow(
      String symbol, String name, int horizonDays, Map<String, RunCell> cells, boolean disagree) {}

  /** 분석 날짜(KST) 하루의 회차들을 나란히 놓는다. dates: 회차가 있는 날짜(최근 것부터). */
  public record RunComparison(
      LocalDate date, List<LocalDate> dates, List<RunInfo> runs, List<RunRow> rows) {}

  /** date 가 null 이면 회차가 있는 가장 최근 날짜. symbol 을 주면 그 종목 예측만 놓는다 - 회차별 적중률 · FLAT 비율도 그 종목 기준. */
  public RunComparison runs(LocalDate date, String symbol) {
    // shortcut: 전체 예측을 읽어 날짜로 거른다(하루 수십 건 규모), 수만 건을 넘으면 날짜 조건 쿼리로 바꾼다.
    List<StockPrediction> all =
        StreamSupport.stream(stockPredictionRepository.findAll().spliterator(), false)
            .filter(p -> p.getCreatedDate() != null)
            .toList();
    List<StockPrediction> mine = ofSymbol(all, symbol);
    List<LocalDate> dates =
        mine.stream()
            .map(p -> p.getCreatedDate().atZone(PredictionMath.MARKET_ZONE_ID).toLocalDate())
            .distinct()
            .sorted(Comparator.reverseOrder())
            .toList();
    LocalDate day = date != null ? date : dates.isEmpty() ? null : dates.get(0);
    if (day == null) {
      return new RunComparison(null, dates, List.of(), List.of());
    }
    List<StockPrediction> ofDay =
        mine.stream()
            .filter(p ->
                p.getCreatedDate().atZone(PredictionMath.MARKET_ZONE_ID).toLocalDate().equals(day))
            .toList();
    Map<UUID, Integer> seqs = runSeqs(all);
    Map<UUID, StockPredictionGrade> grades = gradesOf(ofDay);
    Map<UUID, StockItem> items = new HashMap<>();
    stockItemRepository
        .findAllById(
            ofDay.stream().map(StockPrediction::getStockItemId).collect(Collectors.toSet()))
        .forEach(item -> items.put(item.getId(), item));
    return compare(day, dates, ofDay, seqs, grades, items);
  }

  static RunComparison compare(
      LocalDate day,
      List<LocalDate> dates,
      List<StockPrediction> ofDay,
      Map<UUID, Integer> seqs,
      Map<UUID, StockPredictionGrade> grades,
      Map<UUID, StockItem> items) {
    Map<UUID, List<StockPrediction>> byRun =
        ofDay.stream().collect(Collectors.groupingBy(StockAnalysisService::runKey));
    List<RunInfo> runs =
        byRun.entrySet().stream()
            .map(e -> {
              List<StockPrediction> list = e.getValue();
              StockPrediction first =
                  list.stream().min(Comparator.comparing(StockPrediction::getCreatedDate)).get();
              List<StockPredictionGrade> graded =
                  list.stream().map(p -> grades.get(p.getId())).filter(g -> g != null).toList();
              return new RunInfo(
                  e.getKey(),
                  seqs.getOrDefault(e.getKey(), 0),
                  first.getCreatedDate(),
                  first.getPromptVersion(),
                  first.getModelId(),
                  first.getReplay(),
                  list.size(),
                  graded.size(),
                  ratePct(graded, StockPredictionGrade::isHit),
                  ratePct(list, p -> Direction.FLAT.name().equals(p.getDirection())));
            })
            .sorted(Comparator.comparingInt(RunInfo::seq))
            .toList();

    Map<String, Map<String, RunCell>> cells = new LinkedHashMap<>();
    Map<String, StockPrediction> keyOf = new HashMap<>();
    for (StockPrediction p : ofDay) {
      String rowKey = p.getStockItemId() + "|" + p.getHorizonDays();
      keyOf.putIfAbsent(rowKey, p);
      StockPredictionGrade g = grades.get(p.getId());
      cells
          .computeIfAbsent(rowKey, k -> new LinkedHashMap<>())
          .put(
              runKey(p).toString(),
              new RunCell(
                  p.getDirection(),
                  p.getConfidence(),
                  p.getRationale(),
                  p.getBaseDate(),
                  g == null ? null : g.isHit(),
                  g == null ? null : g.getActualDirection(),
                  g == null ? null : g.getActualChangePct()));
    }
    List<RunRow> rows =
        cells.entrySet().stream()
            .map(e -> {
              StockPrediction p = keyOf.get(e.getKey());
              StockItem item = items.get(p.getStockItemId());
              boolean disagree =
                  e.getValue().values().stream().map(RunCell::direction).distinct().count() > 1;
              return new RunRow(
                  item == null ? null : item.getSymbol(),
                  item == null ? null : item.getName(),
                  p.getHorizonDays(),
                  e.getValue(),
                  disagree);
            })
            .sorted(
                Comparator.comparing((RunRow r) -> r.name() == null ? "" : r.name())
                    .thenComparingInt(RunRow::horizonDays))
            .toList();
    return new RunComparison(day, dates, runs, rows);
  }

  /** symbol 이 비면 그대로, 아니면 그 종목 예측만(없는 종목이면 빈 목록). */
  private List<StockPrediction> ofSymbol(List<StockPrediction> all, String symbol) {
    if (symbol == null || symbol.isBlank()) {
      return all;
    }
    StockItem item = stockItemRepository.findBySymbol(symbol);
    return item == null
        ? List.of()
        : all.stream().filter(p -> item.getId().equals(p.getStockItemId())).toList();
  }

  private Map<UUID, StockPredictionGrade> gradesOf(List<StockPrediction> predictions) {
    if (predictions.isEmpty()) {
      return Map.of();
    }
    return stockPredictionGradeRepository
        .findByPredictionIdIn(predictions.stream().map(StockPrediction::getId).toList())
        .stream()
        .collect(Collectors.toMap(StockPredictionGrade::getPredictionId, Function.identity()));
  }

  private static boolean isBlank(String text) {
    return text == null || text.isBlank();
  }
}

package net.luversof.api.stock.service.analysis;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import net.luversof.api.stock.domain.OpenApiConfig;
import net.luversof.api.stock.service.kis.KisAuthService;
import net.luversof.core.calendar.KrxTradingDays;

/**
 * 시황 분석의 시장 상황 블록: 간밤 미국 시장 · 변동성 · 금리 · 환율 · 국내 지수의 1 · 5 거래일 변화율.
 *
 * <p>사용자 요청 2026-11-10: 종목 뉴스만으로는 판단 근거가 좁다 - 특히 보유 종목 다수가 ETF 라 기초지수 · 환율이 방향을 정한다. 이미 쓰는 KIS 키로
 * 하루 한 번 8 개를 부른다(일별 시세). 한 지표가 실패해도 나머지는 싣고 실패한 것은 unavailable 에 적는다 - 예측은 그 사실을 알고 판단한다.
 */
@Service
public class MarketContextService {

  private static final Logger log = LoggerFactory.getLogger(MarketContextService.class);

  private static final DateTimeFormatter KIS_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

  /** 아침 작업이 입력을 만들 때 한 번, 예측 저장 때 한 번 - 그 사이 KIS 를 다시 부르지 않는다. */
  private static final Duration CACHE_TTL = Duration.ofMinutes(30);

  /** 1 · 5 거래일 변화율을 내려면 6 거래일이 필요하다 - 미국 연휴가 끼어도 남게 넉넉히. */
  private static final int LOOKBACK_DAYS = 20;

  /** KIS 일별 시세: OVERSEAS = 해외지수 · 환율 · 금리(FHKST03030100), DOMESTIC = 국내 업종지수(FHKUP03500100). */
  enum Kind {
    OVERSEAS,
    DOMESTIC
  }

  /** marketCode: 해외는 N(지수) · X(환율) · I(금리), 국내는 U(업종). */
  record Def(String key, String name, Kind kind, String marketCode, String code) {}

  static final List<Def> DEFS =
      List.of(
          new Def("SPX", "S&P 500", Kind.OVERSEAS, "N", "SPX"),
          new Def("COMP", "NASDAQ", Kind.OVERSEAS, "N", "COMP"),
          new Def("SOX", "PHLX Semiconductor", Kind.OVERSEAS, "N", "SOX"),
          new Def("VIX", "VIX", Kind.OVERSEAS, "N", "VIX"),
          new Def("USDKRW", "USD/KRW", Kind.OVERSEAS, "X", "FX@KRW"),
          new Def("US10Y", "US 10Y", Kind.OVERSEAS, "I", "Y0202"),
          new Def("KOSPI", "KOSPI", Kind.DOMESTIC, "U", "0001"),
          new Def("KOSDAQ", "KOSDAQ", Kind.DOMESTIC, "U", "1001"));

  public record MarketLine(
      String key,
      String name,
      LocalDate lastDate,
      BigDecimal close,
      BigDecimal change1dPct,
      BigDecimal change5dPct) {}

  public record MarketContext(
      Instant fetchedAt, List<MarketLine> lines, List<String> unavailable) {}

  @Autowired private KisAuthService kisAuthService;
  @Autowired private RestTemplate kisRestTemplate;

  @Autowired
  private net.luversof.api.stock.repository.StockMarketDailyRepository stockMarketDailyRepository;

  /**
   * KOSPI200 야간선물 줄의 key. 값은 KIS 가 아니라 DB(StockMarketDaily, MarketDailyCollectService 가 쌓는다)에서 읽는다.
   */
  static final String NIGHT_FUTURES_KEY = "K200NF";

  /** NXT 장전가 줄의 key 앞부분(NXT_종목코드). 규칙 대상 종목의 다음 거래일 장전 가격 · 기준일 종가 대비 변화율(prompt v10). */
  static final String PREMARKET_KEY_PREFIX = "NXT_";

  /**
   * 아침 분석이 보는 장전 가격: 이 시각(HHmmss) 전 마지막 1 분봉. 아침 작업 시각(08:30)과 같다. 리플레이(한 종목 247 일)에서 08:05 ~ 08:49
   * 어느 시각이든 D+1 64 ~ 66.5 로 같았다.
   */
  static final String PREMARKET_INPUT_CUTOFF = "083000";

  @Autowired private MarketDailyCollectService marketDailyCollectService;

  @Autowired private net.luversof.api.stock.repository.StockItemRepository stockItemRepository;

  @Autowired
  private net.luversof.api.stock.repository.StockPriceHistoryRepository stockPriceHistoryRepository;

  @Value("${kis.api.base-url:https://openapi.koreainvestment.com:9443}")
  private String baseUrl;

  private volatile MarketContext cached;

  /** 리플레이(지난 기준일) 결과 - 지난 날의 일별 시세는 바뀌지 않으니 TTL 없이 둔다. */
  private final java.util.Map<String, MarketContext> pastCache =
      new java.util.concurrent.ConcurrentHashMap<>();

  /** 굳은 장전가(종목@날짜). 시황 분석 화면이 열 때마다 KIS 를 종목 수만큼 불러 0.4 초가 더 걸렸다. */
  private final java.util.Map<String, BigDecimal> settledPremarket =
      new java.util.concurrent.ConcurrentHashMap<>();

  /** 마지막으로 돌려준 시장 입력과 그 (기준일, 시점). */
  private record Served(LocalDate asOf, AnalysisSlot slot, MarketContext context) {}

  private volatile Served lastServed;

  /**
   * 실시간 예측 스냅샷용: 같은 (기준일, 시점) 으로 마지막에 돌려준 시장 입력, 없으면 null. 예전에는 asOf 없는 실시간 캐시를 돌려줬는데, 실시간 회차도 asOf
   * 를 주며 입력을 받아(2026-11-27) 스냅샷이 비거나 다른 때 만든 캐시가 남았다(2026-12-15 새벽 실행에서 발견).
   */
  public MarketContext lastFetched(LocalDate asOf, AnalysisSlot slot) {
    Served s = lastServed;
    return s != null && java.util.Objects.equals(s.asOf(), asOf) && s.slot() == slot
        ? s.context()
        : null;
  }

  public MarketContext fetch(UUID userId) {
    return fetch(userId, null);
  }

  /** 저녁 분석 기준의 리플레이(아래 EVENING). */
  public MarketContext fetch(UUID userId, LocalDate asOf) {
    return fetch(userId, asOf, AnalysisSlot.EVENING);
  }

  /**
   * asOf: 리플레이 기준일. 국내 지수는 asOf 까지. 해외는 저녁 분석(asOf 20:00 KST)이면 asOf 전날(미국 날짜)까지 - asOf 날짜의 미국 장은
   * 한국 시간으로 다음 날 새벽에 끝난다. morning(다음 거래일 08:00 KST, 아침 작업 시각)이면 asOf 날짜의 미국 장까지 들어간다. null 이면 지금.
   */
  public MarketContext fetch(UUID userId, LocalDate asOf, AnalysisSlot slot) {
    MarketContext base = fetchCached(userId, asOf, slot);
    // 야간 거래는 기준일 18:00 ~ 다음 날 06:00 - 16:00 · 20:00 시점에는 아직 열려 있어 넣지 않는다.
    if (asOf == null || slot.nightFutures()) {
      base = withNightFutures(base, asOf);
    }
    // 장전가는 분 단위로 바뀌어 캐시에 두지 않는다. 08:30 전 시점에는 없다(다음 날 아침 값이다).
    MarketContext out = asOf == null || slot.premarket() ? withPremarket(base, userId, asOf) : base;
    lastServed = new Served(asOf, slot, out);
    return out;
  }

  /**
   * 야간선물 줄은 캐시 밖에서 DB 로 붙인다. 실시간 캐시(30 분)에 두면 야간 행이 저장되기 전에 만든 입력이 계속 쓰였다(2026-12-15 05:05 첫 새벽 실행:
   * 04:53 에 만든 입력이 남아 05:05:03 에 저장된 야간 값을 못 보고 K200NF 없이 분석).
   */
  private MarketContext withNightFutures(MarketContext base, LocalDate asOf) {
    List<MarketLine> lines = new ArrayList<>(base.lines());
    List<String> unavailable = new ArrayList<>(base.unavailable());
    MarketLine night =
        nightFuturesLine(asOf != null ? asOf : LocalDate.now(PredictionMath.MARKET_ZONE_ID));
    if (night == null) {
      unavailable.add(NIGHT_FUTURES_KEY);
    } else {
      lines.add(night);
    }
    return new MarketContext(base.fetchedAt(), lines, unavailable);
  }

  private MarketContext withPremarket(MarketContext base, UUID userId, LocalDate asOf) {
    if (userId == null) {
      return base;
    }
    List<MarketLine> lines = new ArrayList<>(base.lines());
    List<String> unavailable = new ArrayList<>(base.unavailable());
    for (String symbol : MarketDailyCollectService.PREMARKET_SYMBOLS) {
      MarketLine line = null;
      try {
        line = premarketLine(userId, symbol, asOf);
      } catch (RuntimeException e) {
        log.warn("market context: premarket {} failed: {}", symbol, e.getMessage());
      }
      if (line == null) {
        unavailable.add(PREMARKET_KEY_PREFIX + symbol);
      } else {
        lines.add(line);
      }
    }
    return new MarketContext(base.fetchedAt(), lines, unavailable);
  }

  /**
   * 실시간 분석의 장전가 기준 종가: 오늘 앞의 마지막 거래일 종가. 오늘 종가가 이미 있으면(장 마감 뒤에 돈 아침 작업) 분석 기준일이 오늘이라 그다음 날 장전가가 아직
   * 없으므로 null - 2026-11-23 16:57 회차가 11-20 대비 11-23 장전 갭(-5.1%)으로 11-24 를 예측했다.
   */
  static net.luversof.api.stock.domain.StockPriceHistory livePremarketBase(
      List<net.luversof.api.stock.domain.StockPriceHistory> latestFirst, LocalDate today) {
    if (latestFirst.isEmpty() || !latestFirst.get(0).getTradeDate().isBefore(today)) {
      return null;
    }
    return latestFirst.get(0);
  }

  /**
   * 기준일 다음 거래일 T 의 장전 가격(PREMARKET_INPUT_CUTOFF 전)과 기준일 종가 대비 변화율. asOf 가 null 이면 T = 오늘, 기준일 = 오늘
   * 앞의 마지막 거래일(오늘 종가가 이미 있으면 null, livePremarketBase). T 의 장전 거래가 아직 없으면(08:00 전 · 휴장) null.
   */
  private MarketLine premarketLine(UUID userId, String symbol, LocalDate asOf) {
    net.luversof.api.stock.domain.StockItem item = stockItemRepository.findBySymbol(symbol);
    if (item == null) {
      return null;
    }
    LocalDate today = LocalDate.now(PredictionMath.MARKET_ZONE_ID);
    var rows =
        stockPriceHistoryRepository
            .findTop2ByStockItemIdAndTradeDateLessThanEqualOrderByTradeDateDesc(
                item.getId(), asOf != null ? asOf : today);
    var baseRow =
        asOf != null ? rows.stream().findFirst().orElse(null) : livePremarketBase(rows, today);
    if (baseRow == null) {
      return null;
    }
    LocalDate t =
        asOf == null
            ? today
            : stockPriceHistoryRepository
                .findTop10ByStockItemIdAndTradeDateGreaterThanOrderByTradeDateAsc(
                    item.getId(), asOf)
                .stream()
                .map(net.luversof.api.stock.domain.StockPriceHistory::getTradeDate)
                .findFirst()
                .orElse(KrxTradingDays.plusTradingDays(asOf, 1));
    java.time.LocalDateTime now = java.time.LocalDateTime.now(PredictionMath.MARKET_ZONE_ID);
    if (!premarketOpened(t, now)) {
      return null;
    }
    String key = symbol + "@" + t;
    BigDecimal price = settledPremarket.get(key);
    if (price == null) {
      OpenApiConfig config = kisAuthService.getValidConfig(userId);
      price =
          MarketDailyCollectService.premarketPriceBefore(
              marketDailyCollectService.fetchPremarketBars(config, symbol, t),
              t,
              PREMARKET_INPUT_CUTOFF);
      if (price == null) {
        return null;
      }
      if (premarketSettled(t, now)) {
        settledPremarket.put(key, price);
      }
    }
    return new MarketLine(
        PREMARKET_KEY_PREFIX + symbol,
        item.getName() + " NXT 장전가",
        t,
        price,
        PredictionMath.changePct(baseRow.getClosePrice(), price),
        null);
  }

  /** T 의 NXT 장전 거래(08:00 시작)가 열렸는지 - 그 전에는 값이 없으니 KIS 를 부르지 않는다. */
  static boolean premarketOpened(LocalDate t, java.time.LocalDateTime now) {
    return !now.isBefore(t.atTime(8, 0));
  }

  /** 장전가(PREMARKET_INPUT_CUTOFF 전 마지막 1 분봉)가 굳었는지 - 늦게 오는 봉을 위해 5 분을 더 둔다. */
  static boolean premarketSettled(LocalDate t, java.time.LocalDateTime now) {
    return !now.isBefore(t.atTime(8, 35));
  }

  private MarketContext fetchCached(UUID userId, LocalDate asOf, AnalysisSlot slot) {
    if (asOf != null) {
      String key = asOf + "@" + slot;
      MarketContext past = pastCache.get(key);
      if (past != null) {
        return past;
      }
      MarketContext result = load(userId, asOf, slot);
      // 다 받은 것만 둔다 - 초당 한도(500)로 몇 개 빠진 결과를 두면 그날은 재기동 전까지 계속 빠진 채로 나온다(2026-11-12 리플레이 입력 146 일).
      if (result.unavailable().isEmpty() && settled(asOf, slot, result.fetchedAt())) {
        pastCache.put(key, result);
      }
      return result;
    }
    MarketContext hit = cached;
    if (hit != null && hit.fetchedAt().isAfter(Instant.now().minus(CACHE_TTL))) {
      return hit;
    }
    MarketContext result = load(userId, null, AnalysisSlot.EVENING);
    if (!result.lines().isEmpty()) {
      cached = result;
    }
    return result;
  }

  /**
   * 그 시점 입력이 더 바뀌지 않는가. 기준일 미국 장(다음 날 06:00 KST 마감)을 보는 시점은 07:00 뒤에 받은 것만 확정이다 - 05:05 새벽 실행이 받은
   * 마감 전 값을 캐시에 두면 나중의 채우기가 확정 종가 대신 그 값을 쓴다(2026-12-17).
   */
  static boolean settled(LocalDate asOf, AnalysisSlot slot, Instant fetchedAt) {
    return !slot.overseasOfBaseDate()
        || !fetchedAt.isBefore(
            asOf.plusDays(1).atTime(7, 0).atZone(PredictionMath.MARKET_ZONE_ID).toInstant());
  }

  private MarketContext load(UUID userId, LocalDate asOf, AnalysisSlot slot) {
    if (userId == null) {
      return new MarketContext(Instant.now(), List.of(), DEFS.stream().map(Def::key).toList());
    }
    OpenApiConfig config;
    try {
      config = kisAuthService.getValidConfig(userId);
    } catch (RuntimeException e) {
      log.warn("market context: KIS config unavailable", e);
      return new MarketContext(Instant.now(), List.of(), DEFS.stream().map(Def::key).toList());
    }
    LocalDate today = asOf != null ? asOf : LocalDate.now(PredictionMath.MARKET_ZONE_ID);
    List<MarketLine> lines = new ArrayList<>();
    List<String> unavailable = new ArrayList<>();
    for (Def def : DEFS) {
      try {
        LocalDate end =
            asOf != null && !slot.overseasOfBaseDate() && def.kind() == Kind.OVERSEAS
                ? today.minusDays(1)
                : today;
        MarketLine line =
            lineOf(def, fetchRowsRetrying(config, def, end.minusDays(LOOKBACK_DAYS), end));
        if (line == null) {
          unavailable.add(def.key());
        } else {
          lines.add(line);
        }
        // shortcut: 초당 한도(EGW00201)를 피하려고 고정 간격만 둔다, 지표를 크게 늘리면 KisStockPriceUpdateService 의 재시도로
        // 옮긴다.
        Thread.sleep(150);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      } catch (RuntimeException e) {
        log.warn("market context: {} failed: {}", def.key(), e.getMessage());
        unavailable.add(def.key());
      }
    }
    return new MarketContext(Instant.now(), lines, unavailable);
  }

  /** cutoff 까지 마지막 주간 종가 날짜의 야간선물(prompt v9, 2026-11-13 채택). 그날 야간 종가가 아직 없으면 null. */
  private MarketLine nightFuturesLine(LocalDate cutoff) {
    LocalDate from = cutoff.minusDays(LOOKBACK_DAYS);
    return nightFuturesLineOf(
        stockMarketDailyRepository.findByCodeAndTradeDateBetweenOrderByTradeDate(
            net.luversof.api.stock.domain.StockMarketDaily.K200F_DAY, from, cutoff),
        stockMarketDailyRepository.findByCodeAndTradeDateBetweenOrderByTradeDate(
            net.luversof.api.stock.domain.StockMarketDaily.K200F_NIGHT, from, cutoff));
  }

  /** change1dPct = 야간 종가 / 같은 날 주간 종가, change5dPct = 야간 종가 / 5 거래일 전 주간 종가. 날짜 오름차순 입력. */
  static MarketLine nightFuturesLineOf(
      List<net.luversof.api.stock.domain.StockMarketDaily> days,
      List<net.luversof.api.stock.domain.StockMarketDaily> nights) {
    if (days.isEmpty()) {
      return null;
    }
    var day = days.getLast();
    var night =
        nights.stream().filter(n -> n.getTradeDate().equals(day.getTradeDate())).findFirst();
    if (night.isEmpty()) {
      return null;
    }
    BigDecimal close = night.get().getClosePrice();
    return new MarketLine(
        NIGHT_FUTURES_KEY,
        "KOSPI200 야간선물",
        day.getTradeDate(),
        close,
        pct(close, day.getClosePrice()),
        days.size() > 5 ? pct(close, days.get(days.size() - 6).getClosePrice()) : null);
  }

  private static BigDecimal pct(BigDecimal now, BigDecimal before) {
    return now.divide(before, 8, java.math.RoundingMode.HALF_UP)
        .subtract(BigDecimal.ONE)
        .movePointRight(2)
        .setScale(4, java.math.RoundingMode.HALF_UP);
  }

  /**
   * 초당 한도(KIS 가 HTTP 500 + EGW00201 로 돌려준다)면 1 초 쉬고 두 번 더 - 리플레이 입력에서 US10Y 가 자주 빠졌다(2026-11-21).
   */
  private List<Map<String, Object>> fetchRowsRetrying(
      OpenApiConfig config, Def def, LocalDate start, LocalDate end) throws InterruptedException {
    for (int attempt = 1; ; attempt++) {
      try {
        return fetchRows(config, def, start, end);
      } catch (RuntimeException e) {
        if (attempt >= 3 || !String.valueOf(e.getMessage()).contains("EGW00201")) {
          throw e;
        }
        Thread.sleep(1000);
      }
    }
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> fetchRows(
      OpenApiConfig config, Def def, LocalDate start, LocalDate end) {
    HttpHeaders headers = new HttpHeaders();
    headers.set("authorization", "Bearer " + config.getAccessToken());
    headers.set("appkey", config.getAppKey());
    headers.set("appsecret", config.getAppSecret());
    headers.set("custtype", "P");
    boolean overseas = def.kind() == Kind.OVERSEAS;
    headers.set("tr_id", overseas ? "FHKST03030100" : "FHKUP03500100");
    String path =
        overseas
            ? "/uapi/overseas-price/v1/quotations/inquire-daily-chartprice"
            : "/uapi/domestic-stock/v1/quotations/inquire-daily-indexchartprice";
    String url =
        UriComponentsBuilder.fromUriString(baseUrl + path)
            .queryParam("FID_COND_MRKT_DIV_CODE", def.marketCode())
            .queryParam("FID_INPUT_ISCD", def.code())
            .queryParam("FID_INPUT_DATE_1", start.format(KIS_DATE))
            .queryParam("FID_INPUT_DATE_2", end.format(KIS_DATE))
            .queryParam("FID_PERIOD_DIV_CODE", "D")
            .build()
            .toUriString();
    Map<String, Object> body =
        kisRestTemplate
            .exchange(url, HttpMethod.GET, new HttpEntity<>(headers), Map.class)
            .getBody();
    if (body == null) {
      return List.of();
    }
    Object rtCd = body.get("rt_cd");
    if (rtCd != null && !"0".equals(rtCd)) {
      throw new IllegalStateException("KIS " + body.get("msg_cd") + " " + body.get("msg1"));
    }
    Object rows = body.get("output2");
    return rows instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
  }

  /** 일별 행 → 마지막 날 종가와 1 · 5 거래일 변화율. 종가가 없거나 0 인 행(휴장 자리)은 뺀다. 행이 2 개 미만이면 null. */
  static MarketLine lineOf(Def def, List<Map<String, Object>> rows) {
    List<Map.Entry<LocalDate, BigDecimal>> closes = new ArrayList<>();
    for (Map<String, Object> row : rows) {
      Object date = row.get("stck_bsop_date");
      Object close = row.get(def.kind() == Kind.OVERSEAS ? "ovrs_nmix_prpr" : "bstp_nmix_prpr");
      if (date == null || close == null || String.valueOf(close).isBlank()) {
        continue;
      }
      BigDecimal value = new BigDecimal(String.valueOf(close).trim());
      if (value.signum() > 0) {
        closes.add(Map.entry(LocalDate.parse(String.valueOf(date), KIS_DATE), value));
      }
    }
    closes.sort(Map.Entry.comparingByKey(Comparator.naturalOrder()));
    if (closes.size() < 2) {
      return null;
    }
    int last = closes.size() - 1;
    BigDecimal close = closes.get(last).getValue();
    return new MarketLine(
        def.key(),
        def.name(),
        closes.get(last).getKey(),
        close,
        PredictionMath.changePct(closes.get(last - 1).getValue(), close),
        last >= 5 ? PredictionMath.changePct(closes.get(last - 5).getValue(), close) : null);
  }
}

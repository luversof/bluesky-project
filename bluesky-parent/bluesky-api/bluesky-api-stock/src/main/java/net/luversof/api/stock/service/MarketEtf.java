package net.luversof.api.stock.service;

import java.time.LocalDate;
import java.util.List;

/**
 * 지수 비교에서 내 ETF 와 견줄 시장 · 업종 · 리츠 · 해외 · 채권 ETF. 월배당 목록(MonthlyDividendProfile)에 넣으면 이번 매수 ·
 * 시뮬레이터에도 나와 따로 둔다. 시세 갱신이 종목을 스스로 만들고 시세를 받으므로, 더하려면 여기 한 줄만 적는다.
 *
 * @param firstDate 시세를 받는 첫날. 10 년 수익률에 필요한 날보다 먼저 상장했으면 {@link #FIRST_DATE}
 */
public record MarketEtf(String symbol, String name, String kind, LocalDate firstDate) {

  /** 코스피200 을 그대로 따라가는 ETF. 비교 기준(KODEX 200TR)과 실제로 살 수 있는 ETF 의 차이를 본다. */
  static final String KOSPI200 = "KOSPI200";

  static final String DOMESTIC = "DOMESTIC";
  static final String SECTOR = "SECTOR";
  static final String OVERSEAS = "OVERSEAS";

  /** 채권 · 금 · 달러. */
  static final String SAFE = "SAFE";

  static final LocalDate FIRST_DATE = IndexComparisonService.PRICE_INDEX_FIRST_DATE;

  /** 화면의 순서이기도 하다. */
  public static final List<MarketEtf> ALL =
      List.of(
          new MarketEtf("069500", "KODEX 200", KOSPI200, FIRST_DATE),
          new MarketEtf("102110", "TIGER 200", KOSPI200, FIRST_DATE),
          new MarketEtf("148020", "RISE 200", KOSPI200, FIRST_DATE),
          new MarketEtf("105190", "ACE 200", KOSPI200, FIRST_DATE),
          new MarketEtf("226490", "KODEX 코스피", DOMESTIC, FIRST_DATE),
          new MarketEtf("229200", "KODEX 코스닥150", DOMESTIC, FIRST_DATE),
          new MarketEtf("495850", "KODEX 코리아밸류업", DOMESTIC, LocalDate.of(2024, 11, 4)),
          new MarketEtf("292150", "TIGER 코리아TOP10", DOMESTIC, LocalDate.of(2018, 3, 30)),
          new MarketEtf("102780", "KODEX 삼성그룹", DOMESTIC, FIRST_DATE),
          new MarketEtf("091160", "KODEX 반도체", SECTOR, FIRST_DATE),
          new MarketEtf("091170", "KODEX 은행", SECTOR, FIRST_DATE),
          new MarketEtf("102970", "KODEX 증권", SECTOR, FIRST_DATE),
          new MarketEtf("140700", "KODEX 보험", SECTOR, FIRST_DATE),
          new MarketEtf("091180", "KODEX 자동차", SECTOR, FIRST_DATE),
          new MarketEtf("305540", "TIGER 2차전지테마", SECTOR, LocalDate.of(2018, 9, 12)),
          new MarketEtf("227540", "TIGER 200 헬스케어", SECTOR, FIRST_DATE),
          new MarketEtf("117700", "KODEX 건설", SECTOR, FIRST_DATE),
          new MarketEtf("466920", "SOL 조선TOP3플러스", SECTOR, LocalDate.of(2023, 10, 5)),
          new MarketEtf("449450", "PLUS K방산", SECTOR, LocalDate.of(2023, 1, 5)),
          new MarketEtf("434730", "HANARO 원자력iSelect", SECTOR, LocalDate.of(2022, 6, 28)),
          new MarketEtf(
              "480460",
              "WON 한국부동산TOP3플러스",
              IndexComparisonService.KIND_REIT,
              LocalDate.of(2024, 4, 30)),
          new MarketEtf(
              "429740", "PLUS K리츠", IndexComparisonService.KIND_REIT, LocalDate.of(2022, 5, 24)),
          new MarketEtf("360750", "TIGER 미국S&P500", OVERSEAS, LocalDate.of(2020, 8, 7)),
          new MarketEtf("133690", "TIGER 미국나스닥100", OVERSEAS, FIRST_DATE),
          new MarketEtf("381180", "TIGER 미국필라델피아반도체나스닥", OVERSEAS, LocalDate.of(2021, 4, 9)),
          new MarketEtf("241180", "TIGER 일본니케이225", OVERSEAS, FIRST_DATE),
          new MarketEtf("192090", "TIGER 차이나CSI300", OVERSEAS, FIRST_DATE),
          new MarketEtf("453870", "TIGER 인도니프티50", OVERSEAS, LocalDate.of(2023, 4, 14)),
          new MarketEtf("148070", "KIWOOM 국고채10년", SAFE, FIRST_DATE),
          new MarketEtf("273130", "KODEX 종합채권(AA-이상)액티브", SAFE, LocalDate.of(2017, 6, 29)),
          new MarketEtf("453850", "ACE 미국30년국채액티브(H)", SAFE, LocalDate.of(2023, 3, 14)),
          new MarketEtf("411060", "ACE KRX금현물", SAFE, LocalDate.of(2021, 12, 15)),
          new MarketEtf("261240", "KODEX 미국달러선물", SAFE, LocalDate.of(2016, 12, 27)));
}

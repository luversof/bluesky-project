package net.luversof.web.gate.stock.util;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesSummary;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient;

/** 내 투자 수익률(시간가중)과 견줄 같은 기간의 코스피200 총수익률(%). */
public final class StockMarketReturnUtil {

  private static final Logger log = LoggerFactory.getLogger(StockMarketReturnUtil.class);

  private StockMarketReturnUtil() {}

  /** 지수를 못 읽어도 화면을 막지 않는다 - 시장과의 비교만 빠진다. */
  public static NavigableMap<LocalDate, Double> load(IndexComparisonClient client) {
    try {
      NavigableMap<LocalDate, Double> index = client.index();
      return index != null ? index : Collections.emptyNavigableMap();
    } catch (RuntimeException ex) {
      log.warn("코스피200 지수 조회 실패", ex);
      return Collections.emptyNavigableMap();
    }
  }

  /**
   * 첫날 전 거래일 종가부터 마지막 날까지. 시간가중 수익률도 전날 평가액에서 시작한다.
   *
   * @param mine 그 기간의 내 성과. 기간 첫날에 가진 것이 없었으면 내 수익률은 산 날부터라 견줄 수 없다
   * @return 지수가 그 기간을 덮지 못하거나 견줄 수 없으면 null
   */
  public static Double returnPct(
      NavigableMap<LocalDate, Double> index,
      LocalDate from,
      LocalDate to,
      TradeProfitTimeSeriesSummary mine) {
    if (index == null
        || from == null
        || to == null
        || mine == null
        || mine.timeWeightedReturnPct() == null
        || mine.openingValue() == null
        || mine.openingValue().signum() <= 0) {
      return null;
    }
    Map.Entry<LocalDate, Double> base = index.lowerEntry(from);
    Map.Entry<LocalDate, Double> last = index.floorEntry(to);
    return base == null || last == null ? null : (last.getValue() / base.getValue() - 1) * 100;
  }

  /** 줄마다의 지수 수익률을 이은 전체 기간. 한 줄이라도 견줄 수 없으면 내 합계와 기간이 달라 null. */
  public static Double chain(List<Double> rows) {
    return rows.isEmpty() || rows.stream().anyMatch(Objects::isNull)
        ? null
        : StockAmountUtil.chain(rows, rate -> rate);
  }
}

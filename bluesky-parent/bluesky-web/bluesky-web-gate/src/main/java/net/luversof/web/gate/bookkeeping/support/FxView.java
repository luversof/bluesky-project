package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import net.luversof.web.gate.bookkeeping.httpexchange.FxRateClient.FxRate;

/**
 * 기준통화 환산(손으로 넣은 월 환율). 환율이 없는 통화는 빼고 더하며 missing 에 남긴다 - 화면이 "환율 없음"으로 알린다.
 *
 * <p>통화별 합을 환율로 곱한 뒤 기준통화 자릿수에서 반올림한다.
 */
public final class FxView {

  private FxView() {}

  public static Map<String, BigDecimal> rates(List<FxRate> rates) {
    return rates.stream().collect(Collectors.toMap(FxRate::currency, FxRate::rate));
  }

  /** 기간 환율을 달별로(달 → 통화 → rate). 환율이 없는 달은 빠진다. */
  public static Map<YearMonth, Map<String, BigDecimal>> ratesByMonth(List<FxRate> rates) {
    var result = new HashMap<YearMonth, Map<String, BigDecimal>>();
    for (var r : rates) {
      result
          .computeIfAbsent(YearMonth.parse(r.month()), m -> new HashMap<>())
          .put(r.currency(), r.rate());
    }
    return result;
  }

  /** 기준통화 금액. 기준통화면 그대로, 환율이 없으면 null. */
  public static BigDecimal toBase(
      BigDecimal amount, String currency, String base, Map<String, BigDecimal> rates) {
    if (currency.equals(base)) {
      return amount;
    }
    var rate = rates.get(currency);
    if (rate == null) {
      return null;
    }
    int digits = Math.max(0, Currency.getInstance(base).getDefaultFractionDigits());
    return amount.multiply(rate).setScale(digits, RoundingMode.HALF_UP);
  }
}

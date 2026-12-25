package net.luversof.web.gate.stock.util;

import java.math.BigDecimal;

import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.support.StockViewSupport;

/** 지수 비교의 갈래 코드(COVERED_CALL · REIT · OTHER)를 사람이 읽는 말로. 모르는 코드는 코드 그대로 보여 준다. */
public final class StockIndexComparisonLabelUtil {

  private StockIndexComparisonLabelUtil() {}

  /** 1 년까지는 "12개월", 그보다 길면 "5년". */
  public static String period(int months) {
    return months > 12 && months % 12 == 0
        ? StockViewSupport.msg("stock.indexComparison.years", String.valueOf(months / 12))
        : StockViewSupport.msg("stock.indexComparison.months", months);
  }

  public static String kind(String kind) {
    if (kind == null) {
      return "-";
    }
    return switch (kind) {
      case "COVERED_CALL" -> MessageUtil.getMessage("stock.indexComparison.kind.COVERED_CALL");
      case "REIT" -> MessageUtil.getMessage("stock.indexComparison.kind.REIT");
      case "OTHER" -> MessageUtil.getMessage("stock.indexComparison.kind.OTHER");
      case "STOCK" -> MessageUtil.getMessage("stock.indexComparison.kind.STOCK");
      case "KOSPI200" -> MessageUtil.getMessage("stock.indexComparison.kind.KOSPI200");
      case "DOMESTIC" -> MessageUtil.getMessage("stock.indexComparison.kind.DOMESTIC");
      case "SECTOR" -> MessageUtil.getMessage("stock.indexComparison.kind.SECTOR");
      case "OVERSEAS" -> MessageUtil.getMessage("stock.indexComparison.kind.OVERSEAS");
      case "SAFE" -> MessageUtil.getMessage("stock.indexComparison.kind.SAFE");
      default -> kind;
    };
  }

  /** 투자 규모가 다른 종목끼리 견줄 수 있게 산 금액에 대한 비율로 적는다. 산 금액이 없으면 null. */
  public static String ofPaid(BigDecimal amount, BigDecimal paid) {
    return paid == null || paid.signum() <= 0
        ? null
        : StockViewSupport.msg(
            "stock.indexComparison.money.ofPaid",
            StockFormatUtil.signedPct(100 * amount.doubleValue() / paid.doubleValue(), 1));
  }
}

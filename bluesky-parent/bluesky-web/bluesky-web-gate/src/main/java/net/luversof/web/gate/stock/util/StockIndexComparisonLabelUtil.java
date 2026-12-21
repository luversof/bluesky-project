package net.luversof.web.gate.stock.util;

import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.support.StockViewSupport;

/** 지수 비교의 갈래 코드(COVERED_CALL · REIT · OTHER)를 사람이 읽는 말로. 모르는 코드는 코드 그대로 보여 준다. */
public final class StockIndexComparisonLabelUtil {

  private StockIndexComparisonLabelUtil() {}

  /** 1 년까지는 "12개월", 그보다 길면 "5년". */
  public static String period(int months) {
    return months > 12 && months % 12 == 0
        ? StockViewSupport.msg("stock.indexComparison.years", String.valueOf(months / 12))
        : StockViewSupport.msg("stock.indexComparison.months", String.valueOf(months));
  }

  public static String kind(String kind) {
    if (kind == null) {
      return "-";
    }
    return switch (kind) {
      case "COVERED_CALL" -> MessageUtil.getMessage("stock.indexComparison.kind.COVERED_CALL");
      case "REIT" -> MessageUtil.getMessage("stock.indexComparison.kind.REIT");
      case "OTHER" -> MessageUtil.getMessage("stock.indexComparison.kind.OTHER");
      default -> kind;
    };
  }
}

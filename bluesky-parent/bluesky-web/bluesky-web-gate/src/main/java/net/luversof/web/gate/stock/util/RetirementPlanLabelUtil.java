package net.luversof.web.gate.stock.util;

import io.github.luversof.boot.context.support.MessageUtil;

/** 은퇴 계획 코드의 이름표. 모르는 코드는 코드 그대로 보인다. */
public final class RetirementPlanLabelUtil {

  private RetirementPlanLabelUtil() {}

  /** 날짜가 정해진 큰돈의 구분. */
  public static String kind(String code) {
    return switch (code) {
      case "STOCK_SALE" -> MessageUtil.getMessage("stock.retirement.event.kind.STOCK_SALE");
      case "OUT" -> MessageUtil.getMessage("stock.retirement.event.kind.OUT");
      case "IN" -> MessageUtil.getMessage("stock.retirement.event.kind.IN");
      default -> code;
    };
  }

  /** 시장 가정의 이름. */
  public static String market(String code) {
    return switch (code) {
      case "base" -> MessageUtil.getMessage("stock.retirement.market.base");
      case "drop" -> MessageUtil.getMessage("stock.retirement.market.drop");
      case "bad" -> MessageUtil.getMessage("stock.retirement.market.bad");
      default -> code;
    };
  }

  /** 시장 가정의 설명. */
  public static String marketHelp(String code) {
    return switch (code) {
      case "base" -> MessageUtil.getMessage("stock.retirement.market.base.help");
      case "drop" -> MessageUtil.getMessage("stock.retirement.market.drop.help");
      case "bad" -> MessageUtil.getMessage("stock.retirement.market.bad.help");
      default -> code;
    };
  }
}

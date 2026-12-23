package net.luversof.web.gate.stock.util;

import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Reason;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Verdict;

/** 내 ETF 점검의 판정과 까닭을 사람이 읽는 말로. */
public final class StockEtfCheckLabelUtil {

  private StockEtfCheckLabelUtil() {}

  public static String verdict(Verdict verdict) {
    return switch (verdict) {
      case CHECK -> MessageUtil.getMessage("stock.etf.check.verdict.check");
      case WATCH -> MessageUtil.getMessage("stock.etf.check.verdict.watch");
      case GOOD -> MessageUtil.getMessage("stock.etf.check.verdict.good");
      case UNKNOWN -> MessageUtil.getMessage("stock.etf.check.verdict.unknown");
    };
  }

  public static String verdictHelp(Verdict verdict) {
    return switch (verdict) {
      case CHECK -> MessageUtil.getMessage("stock.etf.check.verdict.check.help");
      case WATCH -> MessageUtil.getMessage("stock.etf.check.verdict.watch.help");
      case GOOD -> MessageUtil.getMessage("stock.etf.check.verdict.good.help");
      case UNKNOWN -> MessageUtil.getMessage("stock.etf.check.verdict.unknown.help");
    };
  }

  public static String reason(Reason reason) {
    return switch (reason) {
      case LOSS -> MessageUtil.getMessage("stock.etf.check.reason.loss");
      case BEHIND_PEERS -> MessageUtil.getMessage("stock.etf.check.reason.behind");
      case PAYOUT_CUT -> MessageUtil.getMessage("stock.etf.check.reason.cut");
    };
  }
}

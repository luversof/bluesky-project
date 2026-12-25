package net.luversof.web.gate.stock.util;

import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Reason;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Standing;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Verdict;
import net.luversof.web.gate.stock.support.StockViewSupport;

/** 내 주식 점검의 판정과 까닭을 사람이 읽는 말로. */
public final class StockEtfCheckLabelUtil {

  private StockEtfCheckLabelUtil() {}

  public static String verdict(Verdict verdict) {
    return switch (verdict) {
      case BEHIND -> MessageUtil.getMessage("stock.etf.check.verdict.behind");
      case MIXED -> MessageUtil.getMessage("stock.etf.check.verdict.mixed");
      case AHEAD -> MessageUtil.getMessage("stock.etf.check.verdict.ahead");
      case UNKNOWN -> MessageUtil.getMessage("stock.etf.check.verdict.unknown");
    };
  }

  public static String market(Standing standing) {
    return switch (standing) {
      case AHEAD -> MessageUtil.getMessage("stock.etf.check.market.ahead");
      case BEHIND -> MessageUtil.getMessage("stock.etf.check.market.behind");
      case UNKNOWN -> MessageUtil.getMessage("stock.etf.check.market.unknown");
    };
  }

  public static String peers(Standing standing) {
    return switch (standing) {
      case AHEAD -> MessageUtil.getMessage("stock.etf.check.peers.ahead");
      case BEHIND -> MessageUtil.getMessage("stock.etf.check.peers.behind");
      case UNKNOWN -> MessageUtil.getMessage("stock.etf.check.peers.unknown");
    };
  }

  /** 배지 색. 앞서면 success, 뒤지면 warning, 모르면 ghost. */
  public static String badge(Standing standing) {
    return switch (standing) {
      case AHEAD -> "badge-success";
      case BEHIND -> "badge-warning";
      case UNKNOWN -> "badge-ghost";
    };
  }

  public static String reason(Reason reason) {
    return switch (reason) {
      case LOSS -> MessageUtil.getMessage("stock.etf.check.reason.loss");
      case SLIPPING -> MessageUtil.getMessage("stock.etf.check.reason.slipping");
      case RECOVERING -> MessageUtil.getMessage("stock.etf.check.reason.recovering");
      case PAYOUT_CUT -> MessageUtil.getMessage("stock.etf.check.reason.cut");
    };
  }

  /** 같은 기간의 코스피200과 견준 차이. 지수를 모르면 빈 글자. */
  public static String gap(PeriodReturn period) {
    return period.indexReturnPct() == null
        ? ""
        : StockViewSupport.msg(
            "stock.etf.check.gap",
            StockFormatUtil.signedPct(
                period.returnPct().subtract(period.indexReturnPct()).doubleValue(), 1));
  }
}

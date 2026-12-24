@import io.github.luversof.boot.context.support.MessageUtil
@import java.net.URLEncoder
@import java.nio.charset.StandardCharsets
@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 같은 종류의 1위. 누르면 비교 차트를 내 종목 · 1위 · 코스피200 세 선만 켠 채 연다(stock-charts.ts 의 show) --%>
@param EtfCheckSupport.EtfCheck check

!{String mine = check.item().name();}
!{String best = check.best().name();}
<a href="/stock/index-comparison?show=${URLEncoder.encode(mine, StandardCharsets.UTF_8)}&amp;show=${URLEncoder.encode(best, StandardCharsets.UTF_8)}" class="link link-hover tap-target-24" aria-label="${StockViewSupport.msg("stock.etf.check.best", best, StockFormatUtil.signedPct(check.bestReturn().doubleValue(), 1))} - ${MessageUtil.getMessage("stock.etf.check.best.overlay")}" data-check-best>${StockViewSupport.msg("stock.etf.check.best", best, StockFormatUtil.signedPct(check.bestReturn().doubleValue(), 1))}</a>

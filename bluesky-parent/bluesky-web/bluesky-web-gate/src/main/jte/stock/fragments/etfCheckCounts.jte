@import io.github.luversof.boot.context.support.MessageUtil
@import java.util.List
@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockEtfCheckLabelUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil
@import net.luversof.web.gate.stock.util.StockMessageSplitUtil

<%-- 내 주식 점검의 결과별 종목 수와 평가액 비중. 점검 탭과 대시보드가 같이 쓴다. --%>
@param List<EtfCheckSupport.EtfCheck> checks

!{var total = checks.stream().map(check -> check.item().money().value()).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);}
!{java.util.function.Function<java.math.BigDecimal, String> weight = value -> total.signum() <= 0 ? "" : StockViewSupport.msg("stock.etf.check.weight", String.format("%.1f", 100 * value.doubleValue() / total.doubleValue()));}

@template._components.ui.statStrip(cols = "grid-cols-2 lg:grid-cols-4", inline = true, content = @`
	@for(var verdict : EtfCheckSupport.Verdict.values())
		!{var group = checks.stream().filter(check -> check.verdict() == verdict).toList();}
		!{int count = group.size();}
		<%-- 판단 보류는 있을 때만 - 0 은 알려 줄 것이 없다. --%>
		@if(count > 0 || verdict != EtfCheckSupport.Verdict.UNKNOWN)
			@template._components.ui.statCard(label = StockEtfCheckLabelUtil.verdict(verdict), value = String.valueOf(count), amount = false, sub = count == 0 ? "" : weight.apply(group.stream().map(check -> check.item().money().value()).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)), tone = verdict == EtfCheckSupport.Verdict.BEHIND && count > 0 ? "warning" : "")
		@endif
	@endfor
	<%-- 12개월 수익률과 달리 내가 산 날부터 센다. 지수 시세보다 먼저 산 종목은 뺀다 --%>
	!{var comparable = checks.stream().filter(check -> check.sinceBuy() != null).map(EtfCheckSupport.EtfCheck::item).toList();}
	@if(!comparable.isEmpty())
		!{var sinceBuy = IndexComparisonViewSupport.total(comparable);}
		<%-- 큰 한 종목이 합계를 끌면 나머지가 반대로 가는 것이 안 보인다 - 부호가 뒤집힐 때만 적는다(2026-12-25) --%>
		!{var decisive = EtfCheckSupport.decisive(checks);}
		!{String without = decisive == null ? "" : StockViewSupport.msg("stock.etf.check.sinceBuy.without", "{0}", decisive.item().name());}
		@template._components.ui.statCard(label = MessageUtil.getMessage("stock.etf.check.sinceBuy"), value = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(sinceBuy.gap())), valueTitle = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(sinceBuy.gap())), tone = StockFormatUtil.amountTone(sinceBuy.gap()), sub = StockIndexComparisonLabelUtil.ofPaid(sinceBuy.gap(), sinceBuy.paid()), subBefore = StockMessageSplitUtil.beforePlaceholder(without), subAmount = decisive == null ? "" : StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(decisive.rest())), subAfter = StockMessageSplitUtil.afterPlaceholder(without), subAmountTone = decisive == null ? "" : StockFormatUtil.amountTone(decisive.rest()))
	@endif
`)

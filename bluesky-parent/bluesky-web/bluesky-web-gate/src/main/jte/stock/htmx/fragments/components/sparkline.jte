@import net.luversof.web.gate.stock.util.StockSparklineUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import io.github.luversof.boot.context.support.MessageUtil
@import java.text.MessageFormat
@param StockSparklineUtil.Sparkline sparkline
@param String cssClass = ""
!{
	// 표 안 작은 종가 추이선(2026-12-02). 좌표는 StockSparklineUtil 이 viewBox(64x18) 기준으로 만든다. 색은 기간 등락(빨강 = 오름 · 파랑 = 내림).
	// 선만으로는 값을 못 읽으니 등락률과 기간을 툴팁 · 낭독 이름으로 준다. 종이에는 찍지 않는다(인쇄 표는 지면 폭 한계).
	// 이 파일에는 빈 줄도, 태그 밖 글자도 두면 안 된다(호출한 자리에 개행이 끼어든다 - infoTip 과 같은 까닭).
	String tone = sparkline.trend() > 0 ? "text-profit" : sparkline.trend() < 0 ? "text-loss" : "text-base-content/60";
	String tip = MessageFormat.format(MessageUtil.getMessage("stock.asset.status.sparkline.tip"), StockFormatUtil.signedPct(sparkline.changePct().doubleValue(), 1), sparkline.from().toString(), sparkline.to().toString());
}
<span class="inline-flex align-middle tooltip print:hidden ${tone} ${cssClass}" data-tip="${tip}" role="img" aria-label="${tip}" data-sparkline><svg viewBox="0 0 ${StockSparklineUtil.WIDTH} ${StockSparklineUtil.HEIGHT}" width="${StockSparklineUtil.WIDTH}" height="${StockSparklineUtil.HEIGHT}" aria-hidden="true" focusable="false"><polyline points="${sparkline.points()}" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" stroke-linecap="round"/></svg></span>

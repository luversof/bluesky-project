@import net.luversof.web.gate.util.CspNonceHolder
@import java.time.LocalDate
@import net.luversof.web.gate.stock.util.StockPeriodTextUtil
@import io.github.luversof.boot.context.support.MessageUtil

@param String pickerName
@param String btnClass
@param boolean canPrev
@param boolean canNext
@param String rangeMode = null
@param LocalDate startDate = null
@param LocalDate endDate = null
@param boolean showRangeText = true
<%-- '전체' 처럼 기간을 안 거는 경우에 대신 적을, 화면이 실제로 덮은 구간. --%>
@param LocalDate coveredStartDate = null
@param LocalDate coveredEndDate = null

!{
	String periodLabel = MessageUtil.getMessage("common.label.period");
	String previousLabel = MessageUtil.getMessage("common.button.previous");
	String nextLabel = MessageUtil.getMessage("common.button.next");
	String previousCompactLabel = MessageUtil.getMessage("common.button.previous.compact");
	String nextCompactLabel = MessageUtil.getMessage("common.button.next.compact");
	// The two edge arrows had no name at all - their whole accessible name was the glyph
	// (measured 2026-09-12: 6 screens x 2 locales, 24 buttons). They do not step one period like
	// the neighbouring buttons; they jump the window to the first or the last data date.
	String jumpEarliestLabel = MessageUtil.getMessage("stock.range.jump.earliest");
	String jumpLatestLabel = MessageUtil.getMessage("stock.range.jump.latest");
	String thisMonthLabel = MessageUtil.getMessage("stock.range.this.month");
	String oneMonthLabel = MessageUtil.getMessage("stock.range.one.month");
	String threeMonthsLabel = MessageUtil.getMessage("stock.range.three.months");
	String sixMonthsLabel = MessageUtil.getMessage("stock.range.six.months");
	String thisYearLabel = MessageUtil.getMessage("stock.range.this.year");
	String oneYearLabel = MessageUtil.getMessage("stock.range.one.year");
	String threeYearsLabel = MessageUtil.getMessage("stock.range.three.years");
	String allLabel = MessageUtil.getMessage("stock.label.period.all");
	String thisMonthCompactLabel = MessageUtil.getMessage("stock.range.this.month.compact");
	String oneMonthCompactLabel = MessageUtil.getMessage("stock.range.one.month.compact");
	String threeMonthsCompactLabel = MessageUtil.getMessage("stock.range.three.months.compact");
	String sixMonthsCompactLabel = MessageUtil.getMessage("stock.range.six.months.compact");
	String thisYearCompactLabel = MessageUtil.getMessage("stock.range.this.year.compact");
	String oneYearCompactLabel = MessageUtil.getMessage("stock.range.one.year.compact");
	String threeYearsCompactLabel = MessageUtil.getMessage("stock.range.three.years.compact");
	String allCompactLabel = MessageUtil.getMessage("stock.label.period.all.compact");
	// "3개월" 처럼 길이가 이름인 단추를 고르면 단추가 이미 말한다. 전체 · 올해 · 직접 고른 기간만 날짜 뒤에 길이를 적는다.
	boolean lengthInButton = rangeMode != null && rangeMode.matches("\\d+");
	String rangeLength = lengthInButton ? "" : startDate != null || endDate != null
		? StockPeriodTextUtil.between(startDate, endDate)
		: StockPeriodTextUtil.between(coveredStartDate, coveredEndDate == null ? null : coveredEndDate.plusDays(1));
	boolean useCompactEnglishLabels = "en".equalsIgnoreCase(org.springframework.context.i18n.LocaleContextHolder.getLocale().getLanguage());
}

<%-- 말풍선은 이름을 줄여 쓴 단추(영어 1M)에만 붙인다 - 한국어는 "1년" 위에 "1년" 이 떴다(2026-12-22).
     단추는 가계부 기간 줄과 같은 공용 ui/rangeButton(2026-12-03). 동작은 date-range-picker.js(data-picker-*). --%>
<div class="date-range-bar flex flex-wrap gap-2 mb-3 items-center">
	<span class="text-xs text-base-content/60 mr-1">${periodLabel}</span>
	@template._components.ui.rangeButton(label = "«", glyph = true, tip = jumpEarliestLabel, disabled = !canPrev, cssClass = "date-range-prev", pickerName = pickerName, pickerAction = "jump", pickerArg = "start")
	@template._components.ui.rangeButton(label = "‹ " + (useCompactEnglishLabels ? previousCompactLabel : previousLabel), tip = previousLabel, disabled = !canPrev, cssClass = "date-range-prev", pickerName = pickerName, pickerAction = "shift", pickerArg = "-1")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? thisMonthCompactLabel : thisMonthLabel, tip = useCompactEnglishLabels ? thisMonthLabel : null, active = "mtd".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "mtd")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? oneMonthCompactLabel : oneMonthLabel, tip = useCompactEnglishLabels ? oneMonthLabel : null, active = "1".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "1")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? threeMonthsCompactLabel : threeMonthsLabel, tip = useCompactEnglishLabels ? threeMonthsLabel : null, active = "3".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "3")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? sixMonthsCompactLabel : sixMonthsLabel, tip = useCompactEnglishLabels ? sixMonthsLabel : null, active = "6".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "6")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? thisYearCompactLabel : thisYearLabel, tip = useCompactEnglishLabels ? thisYearLabel : null, active = "ytd".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "ytd")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? oneYearCompactLabel : oneYearLabel, tip = useCompactEnglishLabels ? oneYearLabel : null, active = "12".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "12")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? threeYearsCompactLabel : threeYearsLabel, tip = useCompactEnglishLabels ? threeYearsLabel : null, active = "36".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "36")
	@template._components.ui.rangeButton(label = useCompactEnglishLabels ? allCompactLabel : allLabel, tip = useCompactEnglishLabels ? allLabel : null, active = "all".equals(rangeMode), cssClass = btnClass, pickerName = pickerName, pickerAction = "set", pickerArg = "0")
	@template._components.ui.rangeButton(label = (useCompactEnglishLabels ? nextCompactLabel : nextLabel) + " ›", tip = nextLabel, disabled = !canNext, cssClass = "date-range-next", pickerName = pickerName, pickerAction = "shift", pickerArg = "1")
	@template._components.ui.rangeButton(label = "»", glyph = true, tip = jumpLatestLabel, disabled = !canNext, cssClass = "date-range-next", pickerName = pickerName, pickerAction = "jump", pickerArg = "end")
	@if(showRangeText && (startDate != null || endDate != null))
		<span class="badge badge-sm font-medium text-base-content/80 ml-1 badge-outline" data-range-text>
			<%-- 배지는 flex 라 글자 · 날짜 상자가 따로 놓이면 줄을 못 바꾼다(실측 2026-09-30 320px/200%: 391px 로 문서 111px 넘침).
			     한 상자에 담아 flex 칸을 하나로 - 그 안에서 물결표 앞뒤로 줄이 바뀌고 날짜는 한 덩어리로 남는다. --%>
			<span class="min-w-0"><span class="whitespace-nowrap date-whole">${startDate != null ? startDate.toString() : "?"}</span> ~ <span class="whitespace-nowrap date-whole">${endDate != null ? endDate.minusDays(1).toString() : "?"}</span>@if(!rangeLength.isEmpty()) · <span class="whitespace-nowrap" data-range-length>${rangeLength}</span>@endif</span>
		</span>
	@elseif(showRangeText && (coveredStartDate != null || coveredEndDate != null))
		<%-- '전체' 는 날짜를 안 보내므로 위 배지가 그릴 값이 없다. 그렇다고 비워 두면 그 구간이 몇 년치인지
			 화면 어디에서도 알 수 없다(종목마다 첫 거래일이 다르다). 조회된 자료의 구간을 대신 적되,
			 기간 필터로 오해하지 않게 '전체' 라고 앞에 붙인다. --%>
		<span class="badge badge-sm font-medium text-base-content/60 ml-1 badge-outline" data-covered-range>
			<span class="min-w-0">${allLabel} · <span class="whitespace-nowrap date-whole">${coveredStartDate != null ? coveredStartDate.toString() : "?"}</span> ~ <span class="whitespace-nowrap date-whole">${coveredEndDate != null ? coveredEndDate.toString() : "?"}</span>@if(!rangeLength.isEmpty()) · <span class="whitespace-nowrap" data-range-length>${rangeLength}</span>@endif</span>
		</span>
	@endif
</div>

<script nonce="${CspNonceHolder.getNonce()}">
	<%-- 이 컴포넌트는 htmx 스왑마다 재렌더되므로 document 위임 + 전역 1회 가드로 바인딩한다. --%>
	if (!window.__dateRangeNavBarBound) {
		window.__dateRangeNavBarBound = true;
		document.addEventListener('click', function(event) {
			var button = event.target && event.target.closest ? event.target.closest('[data-picker-action]') : null;
			if (!button) {
				return;
			}
			var picker = window[button.dataset.picker];
			if (!picker) {
				return;
			}
			var action = button.dataset.pickerAction;
			var arg = button.dataset.pickerArg;
			if (action === 'jump') {
				picker.jumpToEdge(arg);
			} else if (action === 'shift') {
				picker.shift(parseInt(arg, 10));
			} else if (action === 'set') {
				picker.set(/^-?\d+$/.test(arg) ? parseInt(arg, 10) : arg, button);
			}
		});
	}
</script>

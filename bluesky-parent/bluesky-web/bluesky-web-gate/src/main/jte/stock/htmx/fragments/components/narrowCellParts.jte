<%-- 휴대폰 폭(sm 아래)에서 접은 두 열의 값을 손익 칸 아래에 적는다. 기간별 · 연도별 성과와 월별 매매 표가 함께 쓴다 - 다섯 열이 다 서면
     기간 이름과 수익률이 한 화면에 같이 안 들어왔다(실측 2026-12-25: 360px 에서 147~155px 넘침). --%>
@param String firstLabel
@param String firstText
@param String secondLabel
@param String secondText

<div class="text-2xs font-normal text-base-content/60 sm:hidden" data-narrow-parts>
	<span class="block whitespace-nowrap">${firstLabel} <span class="amount-value">${firstText}</span></span>
	<span class="block whitespace-nowrap">${secondLabel} <span class="amount-value">${secondText}</span></span>
</div>

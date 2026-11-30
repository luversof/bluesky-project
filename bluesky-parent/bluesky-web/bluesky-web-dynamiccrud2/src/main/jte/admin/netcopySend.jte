<%-- 망복사: 받는 망에 보내는 중(UDP-6625 설정 · 6626 데이터). 이 망 서버가 서명한 표 · 내용과 받는 망 주소 · 결과를 그릴 주소를 script 에 싣고,
     js/netcopy.js 가 받는 망에 직접 보낸 뒤 결과 화면으로 바꾼다 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t

@param String target
@param boolean apply
@param String payload
@param String title = null

<div class="grid gap-4" data-netcopy-send>
	<h2 class="font-semibold">${title != null ? title : t("netcopy.title", target)}</h2>
	<p class="hint" role="status">${t(apply ? "netcopy.sendingApply" : "netcopy.sendingCheck", target)}</p>
	<script type="application/json">$unsafe{payload}</script>
</div>

<%-- 망복사: 받는 망에 보내는 중(UDP-6625). 이 망 서버가 서명한 표 · 내용을 js/netcopy.js 가 받는 망에 직접 보내고 결과 화면(admin/netcopyResult)으로 바꾼다 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import net.luversof.web.dynamiccrud2.netcopy.NetCopySender.Prepared

@param String target
@param boolean apply
@param Prepared prepared
@param String source
@param String menus

<div class="grid gap-4" data-netcopy-send data-url="${prepared.url()}" data-target="${target}" data-source="${source}"
	data-apply="${String.valueOf(apply)}" data-menus="${menus}">
	<h2 class="font-semibold">${t("netcopy.title", target)}</h2>
	<p class="hint" role="status">${t(apply ? "netcopy.sendingApply" : "netcopy.sendingCheck", target)}</p>
	<script type="application/json">$unsafe{net.luversof.web.dynamiccrud2.netcopy.NetCopyController.scriptJson(prepared)}</script>
</div>

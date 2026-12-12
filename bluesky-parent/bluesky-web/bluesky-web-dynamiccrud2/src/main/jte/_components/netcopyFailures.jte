<%-- 망복사 검사 · 저장에서 불가 항목만 모은 경고 상자(설정 · 데이터 결과 레이어가 함께 쓴다) --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Result
@import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Status
@param Result result

@template._components.alert(tone = "warning", cssClass = "", content = @`
	<p class="font-semibold">${t("netcopy.failures", result.failures())}</p>
	<ul class="list-disc pl-5 text-sm">
		@for(var item : result.items())
			@if(item.status() == Status.FAIL)
				<li><span class="font-mono">${item.path()}</span> - ${item.reason()}</li>
			@endif
		@endfor
	</ul>
`)

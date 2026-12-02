<%-- 망복사(데이터) 검사 · 저장 결과 레이어(UDP-6626). 행마다 새로 생김 · 바뀜(바뀌는 칸) · 같음 · 불가(사유), 불가는 맨 위에 모은다.
     검사 뒤 복사는 새로 생김 · 바뀜 행만 다시 보낸다(같음 · 불가는 뺀다). 저장은 행마다라 실패한 행만 남는다 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Result
@import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Status

@param String target
@param boolean apply = false
@param String menu = null
@param Result result = null
@param int passCount = 0
@param String passJson = "[]"
@param String mode = "upsert"
@param String rowsJson = "[]"
@param String error = null

<div class="grid gap-4">
	<h2 class="font-semibold">${t("netcopy.data.title", target)}</h2>
	<%-- 복사 방식(사용자 결정 11-30): 같은 행이면 고치고 없으면 넣기 / 늘 새로 넣기. 바꾸면 같은 행들로 다시 검사 --%>
	@if(!apply && menu != null)
		<div class="flex flex-wrap items-center gap-2 text-sm">
			<span class="font-semibold">${t("netcopy.data.mode")}</span>
			@for(var m : java.util.List.of("upsert", "insert"))
				<form hx-post="/admin/netcopy/data/prepare" hx-target="#netcopyPanel">
					<input type="hidden" name="target" value="${target}" />
					<input type="hidden" name="menu" value="${menu}" />
					<input type="hidden" name="mode" value="${m}" />
					<input type="hidden" name="rowsJson" value="${rowsJson}" />
					<button class="btn btn-sm ${m.equals(mode) ? "btn-primary" : "btn-ghost"}" aria-pressed="${String.valueOf(m.equals(mode))}">${t("netcopy.data.mode." + m)}</button>
				</form>
			@endfor
			@template._components.help(text = t("netcopy.data.mode.help"), label = t("common.helpFor", t("netcopy.data.mode")))
		</div>
	@endif
	@template._components.alert(message = error, cssClass = "")
	@if(result != null)
		@if(apply)
			@template._components.alert(message = t("netcopy.data.applied", result.items().size() - result.failures(), result.failures()),
				tone = result.failures() == 0 ? "success" : "warning", cssClass = "")
		@endif
		@if(result.failures() > 0)
			<div class="alert alert-warning items-start" role="alert">
				<span class="alert-icon mt-1">@template._components.btnIcon(name = "warning")</span>
				<div class="min-w-0 flex-1">
				<p class="font-semibold">${t("netcopy.failures", result.failures())}</p>
				<ul class="list-disc pl-5 text-sm">
					@for(var item : result.items())
						@if(item.status() == Status.FAIL)
							<li><span class="font-mono">${item.path()}</span> - ${item.reason()}</li>
						@endif
					@endfor
				</ul>
				</div>
			</div>
		@endif
		<div class="overflow-auto max-h-[55vh]">
			<table class="table table-compact">
				<thead><tr><th>${t("netcopy.data.col.row")}</th><th>${t("netcopy.col.status")}</th><th>${t("netcopy.col.detail")}</th></tr></thead>
				<tbody>
					@for(var item : result.items())
						<tr>
							<td class="font-mono text-xs">${item.path()}</td>
							<td class="whitespace-nowrap"><span class="badge ${item.status() == Status.FAIL ? "badge-error" : item.status() == Status.NEW ? "badge-primary" : item.status() == Status.CHANGED ? "badge-warning" : ""}">${t("netcopy.status." + item.status().name())}</span></td>
							<td class="text-xs">${String.join(", ", item.changes())}@if(item.reason() != null && item.status() != Status.FAIL)<div class="hint">${item.reason()}</div>@endif</td>
						</tr>
					@endfor
				</tbody>
			</table>
		</div>
	@endif
	<div class="flex gap-2 justify-end">
		<button type="button" class="btn btn-ghost" data-modal-close>${t("common.close")}</button>
		@if(!apply && result != null && passCount > 0)
			<form hx-post="/admin/netcopy/data/prepare" hx-target="#netcopyPanel" hx-confirm="${t("netcopy.data.applyConfirm", target, passCount)}">
				<input type="hidden" name="target" value="${target}" />
				<input type="hidden" name="menu" value="${menu}" />
				<input type="hidden" name="apply" value="true" />
				<input type="hidden" name="mode" value="${mode}" />
				<input type="hidden" name="rowsJson" value="${passJson}" />
				<button class="btn btn-primary">${t("netcopy.data.apply", passCount)}</button>
			</form>
		@endif
	</div>
</div>

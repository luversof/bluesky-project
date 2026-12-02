<%-- 망복사(설정) 검사 · 저장 결과 레이어(UDP-6625). 불가 항목을 맨 위에 모으고(사용자 요청 11-30), 검사 뒤에는 불가 메뉴를 뺀 나머지로 복사한다 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import java.util.List
@import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Result
@import net.luversof.web.dynamiccrud2.netcopy.NetCopySettingsService.Status

@param String target
@param boolean apply = false
@param Result result = null
@param List<String> passIds = List.of()
@param String error = null

<div class="grid gap-4">
	<h2 class="font-semibold">${t("netcopy.title", target)}</h2>
	@template._components.alert(message = error, cssClass = "")
	@if(result != null)
		@if(apply)
			@template._components.alert(message = result.applied() ? t("netcopy.applied", result.items().size()) : t("netcopy.notApplied"),
				tone = result.applied() ? "success" : "error", cssClass = "")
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
				<thead><tr><th>${t("netcopy.col.kind")}</th><th>${t("netcopy.col.path")}</th><th>${t("netcopy.col.status")}</th><th>${t("netcopy.col.detail")}</th></tr></thead>
				<tbody>
					@for(var item : result.items())
						<tr>
							<td class="whitespace-nowrap">${t("netcopy.kind." + item.kind())}</td>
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
		@if(!apply && result != null && !passIds.isEmpty())
			<form hx-post="/admin/netcopy/prepare" hx-target="#netcopyPanel" hx-confirm="${t("netcopy.applyConfirm", target, passIds.size())}">
				<input type="hidden" name="target" value="${target}" />
				<input type="hidden" name="apply" value="true" />
				@for(var id : passIds)
					<input type="hidden" name="menu" value="${id}" />
				@endfor
				<button class="btn btn-primary">${t("netcopy.apply", passIds.size())}</button>
			</form>
		@endif
	</div>
</div>

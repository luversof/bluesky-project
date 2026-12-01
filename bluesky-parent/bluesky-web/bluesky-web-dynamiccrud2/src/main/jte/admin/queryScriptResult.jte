<%-- 쿼리 실행 - 변경 결과(htmx 조각, admin/queryTest 의 #t-result, UDP-6642). 문장마다 종류 · 고치는 테이블 · 행 수.
     검사(롤백)가 통과하면 [반영] - checked(검사한 쿼리 해시)가 함께 가서 쿼리를 고친 뒤 누르면 서버가 막는다. 확인창에 지금 망 이름 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@param net.luversof.web.dynamiccrud2.admin.service.QueryService.ScriptRun script
@param String netProfile = null

@template._components.alert(message = script.error(), cssClass = "")
@if(script.error() == null)
	<p class="hint mb-2" role="status">
		${t(script.applied() ? "admin.query.script.applied" : "admin.query.script.checked", script.statements().size(), script.total())}
	</p>
@endif
@if(!script.statements().isEmpty())
	<div class="relative overflow-x-auto max-h-[50vh]">
		<table class="table table-compact" aria-label="${t("admin.query.script.check")}">
			<thead class="whitespace-nowrap"><tr><th class="text-right">#</th><th>${t("index.col.kind")}</th><th>${t("admin.query.script.col.tables")}</th><th class="text-right">${t("admin.query.script.col.rows")}</th><th>${t("admin.query.script.col.statement")}</th></tr></thead>
			<tbody>
				@for(var i = 0; i < script.statements().size(); i++)
					!{var s = script.statements().get(i);}
					<tr>
						<td class="text-right">${i + 1}</td>
						<td>@if(s.kind() != null)<span class="badge">${s.kind().name()}</span>@endif</td>
						<td class="font-mono text-xs whitespace-nowrap">${s.tables()}</td>
						<td class="text-right">${s.rows() < 0 ? "-" : String.valueOf(s.rows())}</td>
						<td class="font-mono text-xs max-w-0 w-full truncate" title="${s.sql()}">${s.sql()}</td>
					</tr>
				@endfor
			</tbody>
		</table>
	</div>
@endif
@if(script.checked() != null)
	<div class="flex flex-wrap items-center justify-end gap-2 mt-2">
		<input type="hidden" name="checked" value="${script.checked()}" />
		<span class="hint">${t("admin.query.script.applyHint")}</span>
		<button class="btn btn-sm btn-error" name="mode" value="APPLY"
			data-confirm="${t("admin.query.script.applyConfirm", netProfile == null ? "-" : netProfile.toUpperCase(java.util.Locale.ROOT), script.statements().size(), script.total())}">${t("admin.query.script.apply")}</button>
	</div>
@endif

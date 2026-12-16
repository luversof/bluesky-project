@import static net.luversof.web.dynamiccrud2.config.Msg.t

<%-- JSON 호출 설명(MenuPageService.apiDoc): 메뉴 관리 화면 "JSON 호출" 카드와 사용 화면 "JSON API" 레이어가 같이 쓴다(DMT2 0c5a3d4) --%>
@param String apiBase
@param java.util.List<net.luversof.web.dynamiccrud2.menu.service.MenuPageService.ApiCall> apiCalls

<div class="grid gap-5">
	@for(var call : apiCalls)
		<section class="grid gap-2">
			<p class="flex flex-wrap items-center gap-2">
				<%-- 쿼리 설정 표와 같은 모양: 종류 배지 · 이름 먼저, 그 뒤 메서드 · 주소 --%>
				<span class="badge ${call.kind() == net.luversof.web.dynamiccrud2.domain.QueryKind.READ ? "badge-primary" : ""}">${call.kind().name()}</span>
				<span class="font-semibold">${call.name()}</span>
				<span class="hint font-mono">${call.method()}</span>
				<code class="code text-sm break-all">${apiBase}${call.path()}</code>
			</p>
			@if(call.rows())
				<p class="hint">$unsafe{t("admin.menu.api.rows")}</p>
			@endif
			@if(!call.params().isEmpty())
				<div class="overflow-x-auto">
					<table class="table" aria-label="${t("admin.menu.api.params", call.name())}">
						<thead><tr><th>${call.method().equals("GET") ? t("admin.menu.api.col.query") : t("admin.menu.api.col.input")}</th><th>${t("admin.table.col.required")}</th><th>${t("admin.menu.api.col.desc")}</th></tr></thead>
						<tbody>
							@for(var param : call.params())
								<tr><td class="font-mono text-xs whitespace-nowrap">${param.name()}</td><td>${param.required() ? "✓" : ""}</td><td>${param.description()}</td></tr>
							@endfor
						</tbody>
					</table>
				</div>
			@endif
		</section>
	@endfor
	<div class="grid gap-2 sm:grid-cols-2">
		<div><p class="text-sm font-semibold mb-1">${t("admin.menu.api.example.list")}</p><pre class="code text-xs overflow-x-auto">{"total": 1, "page": 0, "pageSize": 20, "sort": null, "descending": false, "message": null,
 "columns": [{"label": "id", "header": "id", "inputType": "TEXT", "sortable": true}],
 "rows": [{"values": ["…"], "row": "…"}]}</pre></div>
		<div><p class="text-sm font-semibold mb-1">${t("admin.menu.api.example.action")}</p><pre class="code text-xs overflow-x-auto">POST  {"inputs": {"name": "…"}, "rows": ["…"]}
200   {"affected": 1}
400   {"error": "…"}</pre></div>
	</div>
</div>

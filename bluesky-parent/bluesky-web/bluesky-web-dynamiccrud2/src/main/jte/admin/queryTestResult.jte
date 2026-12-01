<%-- 테스트 조회 결과(htmx 조각, admin/queryTest 의 #t-result). 파라미터 입력칸(v.이름) · 오류 · 결과 표. 제목은 결과 이름 그대로(필드 설정을 적용하지 않은 날 결과) --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@param net.luversof.web.dynamiccrud2.admin.service.QueryService.TestRun run

@if(!run.params().isEmpty())
	<fieldset class="grid gap-2">
		<legend class="text-sm font-semibold mb-1">${t("admin.query.testRead.params")}</legend>
		<div class="flex flex-wrap gap-3">
			@for(var param : run.params().entrySet())
				@template._components.field(label = param.getKey(), forId = "t-v-" + param.getKey(), inline = true, content = @`
					<input id="t-v-${param.getKey()}" class="input input-sm" name="v.${param.getKey()}" value="${param.getValue()}" />
				`)
			@endfor
		</div>
		<p class="hint">${t("admin.query.testRead.paramsHint")}</p>
	</fieldset>
@endif
@template._components.alert(message = run.error(), cssClass = "")
@if(run.result() != null)
	!{var result = run.result();}
	<p class="hint mt-2 mb-2" role="status">
		${t("admin.query.testRead.summary", result.rows().size(), run.millis())}
		@if(run.limited()) ${t("admin.query.testRead.limited", net.luversof.web.dynamiccrud2.admin.service.QueryService.TEST_ROWS)}@endif
	</p>
	@if(result.rows().isEmpty())
		@template._components.emptyState(message = t("admin.inspect.preview.empty"))
	@else
		<div class="relative overflow-x-auto max-h-[60vh]">
			<table class="table table-compact" aria-label="${t("admin.query.testRead")}">
				<thead><tr>@for(var label : result.labels())<th class="whitespace-nowrap">${label}</th>@endfor</tr></thead>
				<tbody>
					@for(var row : result.rows())
						<tr>
							@for(var value : row)
								@template._components.cellValue(value = value == null ? null : net.luversof.web.dynamiccrud2.menu.service.ValueConverter.toText(value),
									inputType = net.luversof.web.dynamiccrud2.domain.InputType.TEXT, nullMark = true)
							@endfor
						</tr>
					@endfor
				</tbody>
			</table>
		</div>
	@endif
@endif

@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import java.util.List
@import net.luversof.web.dynamiccrud2.domain.DbField
@import net.luversof.web.dynamiccrud2.domain.DbTable
@import net.luversof.web.dynamiccrud2.domain.InputType

@param DbTable dbTable
@param List<DbField> fields
@param InputType[] inputTypes
@param java.util.UUID menuId = null
@param net.luversof.web.dynamiccrud2.admin.service.SearchService.TableIndexes indexes
@param java.util.Set<String> indexLeading = null
@param String databaseType
@param String targetNoun = net.luversof.web.dynamiccrud2.config.Msg.t("target.table")
@param java.util.List<net.luversof.web.dynamiccrud2.admin.controller.Crumb> breadcrumb = null
@param String error = null
@param String notice = null
@param java.util.List<net.luversof.web.dynamiccrud2.admin.controller.Crumb> sharedMenus = java.util.List.of()

!{var tableId = dbTable.getId().toString();}
!{var menuQuery = menuId == null ? "" : "?menu=" + menuId;}
<%-- 설정 칸이 많아 가로 스크롤이 생겨(사용자 지적 12-02) 칸을 묶음 탭으로 나눠 보인다. 숨긴 칸도 폼에 남아 함께 저장된다(js/ui.js [data-field-tab]) --%>
!{var colGroups = java.util.Map.of("label", "basic", "inputType", "basic", "sort", "basic", "update", "basic",
	"options", "display", "dateFormat", "display", "maxLength", "input", "placeholder", "input", "fieldHelp", "input");}

<%-- 변경 이력은 메뉴 관리 화면과 같게 제목 줄 오른쪽 끝(사용자 결정 11-26) --%>
@template._layout.layout(title = t("admin.table.title", targetNoun, dbTable.getTableName()), breadcrumb = breadcrumb, titleActions = @`
	<a class="btn btn-sm" href="/admin/table/${tableId}/history${menuQuery}">@template._components.btnIcon(name = "history")${t("admin.history.title")}</a>
`, content = @`
	@template._components.alert(message = error)
	@template._components.alert(message = notice, tone = "success")
	<%-- 필드 설정은 메뉴가 아니라 테이블 단위(같은 테이블을 쓰는 메뉴가 함께 씀) - 함께 쓰는 메뉴 수 · 링크는 아래 늘 보이는 줄에 있어 제목에 되풀이하지 않는다(사용자 요청 12-02) --%>
	@template._components.guide(title = t("admin.table.guide.title", targetNoun), rememberKey = "table-guide", content = @`
		<p>$unsafe{t("admin.table.guide.intro", targetNoun)}</p>
		<ul class="mt-1">
			<li>$unsafe{t("admin.table.guide.alias")}</li>
			<li>$unsafe{t("admin.table.guide.perMenu")}</li>
		</ul>
	`)
	<%-- 함께 쓰는 메뉴는 안내를 펼치지 않아도 바로 가게 늘 보인다(사용자 요청 12-02) --%>
	@if(!sharedMenus.isEmpty())
		<p class="text-sm mb-4">${t("admin.table.sharedMenus", targetNoun, sharedMenus.size())}
			@for(var i = 0; i < sharedMenus.size(); i++)@if(i > 0) · @endif<a class="link link-hover" href="${sharedMenus.get(i).href()}">${sharedMenus.get(i).label()}</a>@endfor
		</p>
	@endif
	<%-- 정렬 허용을 정할 때 보도록 필드 표 위에 둔다(메뉴 관리 화면과 같은 표) --%>
	@template._components.card(title = t("index.tableLabel", targetNoun), help = t("admin.table.index.help"), body = @`
		@template._components.indexTable(table = indexes)
	`)
	<%-- 망복사 데이터 짝 맞출 칸(UDP-6626): 자동 증가가 아닌 PK · 유니크 키가 없을 때만 쓴다(그 둘이 먼저) --%>
	@template._components.card(title = t("admin.table.copyKeys"), help = t("admin.table.copyKeys.help"), body = @`
		<form method="post" action="/admin/netcopy/table/${tableId}/copy-keys${menuQuery}" data-dirty-form class="flex flex-wrap items-center gap-2">
			<input class="input input-sm font-mono w-80" name="copyKeys" value="${String.join(", ", dbTable.getCopyKeys())}"
				placeholder="${t("admin.table.copyKeys.placeholder")}" aria-label="${t("admin.table.copyKeys")}" />
			<button class="btn btn-sm btn-primary" data-dirty-save>@template._components.btnIcon(name = "check")${t("common.save")}</button>
		</form>
	`)
	<%-- 열 설명은 표 머리의 ⓘ(설명은 아래로 펼쳐져 행 위에 뜬다, 오른쪽 열은 왼쪽으로 - help alignEnd). 카드 도움말은 공통 설명만.
	     "필수" 열은 없다 - 입력 필수는 작업마다 쿼리 화면 파라미터에서 정한다(2026-11-19 사용자 결정) --%>
	@template._components.card(title = t("admin.table.fields"), help = t("admin.table.fields.help", targetNoun), actions = @`
		<span class="hint">${t("admin.table.readAt", dbTable.getColumnsReadDate() == null ? "-" : dbTable.getColumnsReadDate().toString())}</span>
		<form method="post" action="/admin/table/${tableId}/resync${menuQuery}">
			<button class="btn btn-sm">${t("admin.table.resync")}</button>
		</form>
	`, body = @`
	@template._components.sourceInfo(dbTable = dbTable, databaseType = databaseType, targetNoun = targetNoun, cssClass = "mb-3 pb-3 border-b border-base-300")
	<div data-field-tab="basic">
	<div class="tabs tabs-box w-fit mb-2" role="tablist" aria-label="${t("admin.table.tabs")}">
		@for(var tab : java.util.List.of("basic", "display", "input"))
			<button type="button" class="tab" role="tab" aria-selected="${"basic".equals(tab)}" data-field-tab-btn="${tab}">${t("admin.table.tab." + tab)}<span class="tab-dot" hidden></span></button>
		@endfor
	</div>
	<div class="relative overflow-x-auto">
		<table class="table" aria-label="${t("admin.table.fields")}">
			<thead>
				<tr>
					<th>${t("admin.table.col.column")}</th><th>${t("admin.table.col.dbType")}</th>
					@for(var col : java.util.List.of("label", "inputType", "maxLength", "options", "dateFormat", "placeholder", "fieldHelp", "sort", "update"))
						<th class="whitespace-nowrap" data-col-group="${colGroups.get(col)}">${t("admin.table.col." + col)}
							@template._components.help(text = t("admin.table.col." + col + ".help"), label = t("admin.table.col.helpLabel", t("admin.table.col." + col)),
								alignEnd = col.equals("sort") || col.equals("update"))</th>
					@endfor
				</tr>
			</thead>
			<tbody>
				@for(int i = 0; i < fields.size(); i++)
					!{var field = fields.get(i);}
					!{var row = "f." + i + ".";}
					<tr>
						<td>
							<span class="font-mono">${field.getColumnName()}</span>
							@if(field.isVirtual())<span class="badge ml-1">${t("admin.table.virtual")}</span>@endif
							@if(field.isMissingInDb())<span class="badge badge-warning ml-1">${t("admin.table.missing")}</span>@endif
							@if(field.isAutoIncrement())<span class="badge ml-1">${t("admin.table.autoIncrement")}</span>@endif
							<input type="hidden" form="fields-form" name="${row}columnName" value="${field.getColumnName()}" />
						</td>
						<td class="text-xs">${field.getDataType()}<br /><span class="hint">${field.getDbComment()}</span></td>
						<td data-col-group="basic"><input class="input input-sm w-40" form="fields-form" name="${row}label" value="${field.getLabel()}" placeholder="${field.getDbComment() == null ? field.getColumnName() : field.getDbComment()}" aria-label="${t("admin.table.aria.label", field.getColumnName())}" /></td>
						<td data-col-group="basic">
							<select class="select select-sm min-w-32" form="fields-form" name="${row}inputType" aria-label="${t("admin.table.aria.inputType", field.getColumnName())}">
								@for(var type : inputTypes)
									<option value="${type.name()}" selected="${type == field.getInputType()}">${type.name()}</option>
								@endfor
							</select>
						</td>
						<td data-col-group="input"><input class="input input-sm w-24" type="number" min="1" form="fields-form" name="${row}maxLength" value="${field.getMaxLength()}" aria-label="${t("admin.table.aria.maxLength", field.getColumnName())}" /></td>
						<td data-col-group="display"><textarea class="textarea textarea-sm w-48 font-mono" rows="2" form="fields-form" name="${row}valueOptions" placeholder="1=…&#10;0=…" aria-label="${t("admin.table.aria.options", field.getColumnName())}">${field.getValueOptions()}</textarea></td>
						<td data-col-group="display"><input class="input input-sm w-36 font-mono" form="fields-form" name="${row}dateFormat" value="${field.getDateFormat()}" placeholder="yyyy-MM-dd" aria-label="${t("admin.table.aria.dateFormat", field.getColumnName())}" /></td>
						<td data-col-group="input"><input class="input input-sm w-36" form="fields-form" name="${row}placeholder" value="${field.getPlaceholder()}" maxlength="100" aria-label="${t("admin.table.aria.placeholder", field.getColumnName())}" /></td>
						<td data-col-group="input"><textarea class="textarea textarea-sm w-48" rows="2" form="fields-form" name="${row}help" aria-label="${t("admin.table.aria.fieldHelp", field.getColumnName())}">${field.getHelp()}</textarea></td>
						<td data-col-group="basic">
							<%-- 체크하면(정렬 허용) 인덱스를 쓰는지 보인다(.sort-cell:has(:checked), CSS 만) --%>
							<div class="sort-cell flex items-center gap-1">
								<input class="checkbox" type="checkbox" form="fields-form" name="${row}sortable" value="true" checked="${field.isSortable()}" disabled="${field.isVirtual()}" aria-label="${t("admin.table.aria.sort", field.getColumnName())}" />
								@if(indexLeading != null && !field.isVirtual())
									@if(indexLeading.contains(field.getColumnName()))
										<span class="index-badge index-ok sort-index whitespace-nowrap" title="${t("admin.table.sortIndex.ok.title")}">✓ ${t("admin.table.sortIndex.ok")}</span>
									@else
										<span class="index-badge index-warn sort-index whitespace-nowrap" title="${t("admin.table.sortIndex.warn.title")}">⚠ ${t("admin.table.sortIndex.warn")}</span>
									@endif
								@endif
								@if(field.isSortableUserSet())<span class="hint whitespace-nowrap">${t("admin.table.userSet")}</span>@endif
							</div>
						</td>
						<td data-col-group="basic">
							<input class="checkbox" type="checkbox" form="fields-form" name="${row}updatable" value="true" checked="${field.isUpdatable()}" disabled="${field.isVirtual()}" aria-label="${t("admin.table.aria.update", field.getColumnName())}" />
							@if(field.isUpdatableUserSet())<span class="hint">${t("admin.table.userSet")}</span>@endif
						</td>
					</tr>
				@endfor
			</tbody>
		</table>
	</div>
	</div>
	<%-- 전체 저장 한 번(줄마다 저장하면 다른 줄에서 고친 것이 사라졌다, 사용자 결정 12-02). 바뀐 칸은 테두리로 보이고 바뀐 것이 있을 때만 저장 단추가 켜진다,
	     보낼 때 바뀌지 않은 줄은 빠진다(js/ui.js [data-dirty-form]). 저장 줄은 표가 길어도 화면 아래에 붙어 있다 --%>
	<form id="fields-form" method="post" action="/admin/table/${tableId}/fields${menuQuery}" data-dirty-form data-dirty-rows></form>
	<div class="field-save-bar">
		<span class="hint" aria-live="polite" data-dirty-count="fields-form" data-template="${t("admin.table.dirtyCount", "{n}")}"></span>
		<button class="btn btn-primary btn-sm" form="fields-form" data-dirty-save>@template._components.btnIcon(name = "check")${t("common.save")}</button>
	</div>
	`)
`)

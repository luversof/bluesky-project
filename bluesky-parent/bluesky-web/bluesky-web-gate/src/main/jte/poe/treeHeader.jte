@import io.github.luversof.boot.context.support.MessageUtil
<%-- 패시브 트리 · 아틀라스 트리 화면 머리: 제목, 패치, 버전(아카이브) 고르기. 두 화면이 같은 마크업을 한 벌씩 들고 있던 것을 합쳤다.
     고르기 동작은 tree.ts 의 [data-poe-ver-select] 가 맡는다. --%>
@param String title
@param String patchLabel
@param java.util.List<String> treeVersions
@param String activeVer
@param String activePatch

@template._components.pageHeader(title = title, size = "text-2xl", cssClass = "", after = @`
		<span class="badge badge-ghost">${patchLabel}</span>
		@if(!treeVersions.isEmpty())
			<%-- 버전별 아카이브 조회 — 빈 값=현행(최신) 데이터 --%>
			<select class="select select-xs select-bordered" data-poe-ver-select aria-label="${MessageUtil.getMessage("poe.tree.version")}">
				<option value="">${MessageUtil.getMessage("poe.tree.version.latest")}</option>
				@for(String v : treeVersions)
					<option value="${v}" selected="${v.equals(activeVer)}">${v}</option>
				@endfor
			</select>
		@endif
		@if(!activeVer.isEmpty())
			<span class="badge badge-warning badge-sm">${MessageUtil.getMessage("poe.tree.version.archive")}@if(!activePatch.isEmpty()) · ${activePatch}@endif — ${MessageUtil.getMessage("poe.tree.version.calclatest")}</span>
		@endif
`)

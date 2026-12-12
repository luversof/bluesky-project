@import gg.jte.Content
@import io.github.luversof.boot.context.support.MessageUtil
@param String pageTitle
@param String patch
@param String latestPatch
@param boolean upToDate
@param String dataDir
@param int gems
@param int uniques
@param int baseItems
@param boolean hasTree
@param boolean hasAtlas
@param java.util.List<net.luversof.web.gate.poe.controller.PoeViewController.DataArtifact> artifacts
@param Long dataLoadedAtEpochMs
@param boolean dataStaleInApi
@param boolean imageMagickInstalled
@param boolean engineAvailable
@param String engineHintKey
@param Content extract
@param Content extraCards = null

!{
	String treeReadyLabel = MessageUtil.getMessage("poe.admin.tree.ready");
	// 데이터 준비 여부 카드용 — 검색 결과 메시지(poe.gems.empty)를 재사용하면 "검색 결과가 없습니다"가 떠 뜻이 어긋난다
	String treeMissingLabel = MessageUtil.getMessage("poe.admin.tree.missing");
	String countUnit = MessageUtil.getMessage("common.count");
}
<%-- PoE1 · PoE2 데이터 관리 화면 본문(버전 · 데이터 카드 · 산출물 · 실행 환경 · 추출). 두 화면이 같은 구성 · 같은 문구를 한 벌씩 들고 있었다(2026-12-13 하나로).
     extraCards: 그 게임에만 있는 데이터 카드(PoE2 룬 · 영혼 핵). extract: 추출 실행 · 상태 영역. --%>
<div class="space-y-4">
	@template._components.pageHeader(title = pageTitle, size = "text-2xl", cssClass = "", after = @`
		<span class="badge badge-ghost">${MessageUtil.getMessage("poe.admin.version.current")}: ${patch == null ? "-" : patch}</span>
		@if(latestPatch == null)
			<span class="badge badge-ghost badge-outline text-base-content/60">${MessageUtil.getMessage("poe.admin.version.unknown")}</span>
		@elseif(upToDate)
			<span class="badge badge-success badge-outline">${MessageUtil.getMessage("poe.admin.version.uptodate")}</span>
		@else
			<span class="badge badge-warning">${java.text.MessageFormat.format(MessageUtil.getMessage("poe.admin.version.outdated"), latestPatch)}</span>
		@endif
	`, actions = @`
		<span class="text-xs text-base-content/60 font-mono min-w-0 [overflow-wrap:anywhere]">${dataDir}</span>
	`)

	<%-- 최초 실행 안내: 데이터가 하나도 없을 때 --%>
	@if(gems == 0 && uniques == 0 && baseItems == 0 && !hasTree)
		@template._components.alert(message = MessageUtil.getMessage("poe.admin.initial.hint"), tone = "info", cssClass = "text-sm")
	@endif

	<!-- 현재 데이터 상태 - 카드 수가 게임마다 달라(5 · 6) 고정 4칸이면 끝 카드가 둘째 줄에 외따로 남는다 -->
	<div class="grid grid-cols-[repeat(auto-fit,minmax(7.5rem,1fr))] gap-3">
		@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
				<div class="text-xs font-semibold text-base-content/60">${MessageUtil.getMessage("poe.tab.gems")}</div>
				<div class="text-xl font-semibold font-mono">${java.text.MessageFormat.format(countUnit, gems)}</div>
		`)
		@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
				<div class="text-xs font-semibold text-base-content/60">${MessageUtil.getMessage("poe.tab.uniques")}</div>
				<div class="text-xl font-semibold font-mono">${java.text.MessageFormat.format(countUnit, uniques)}</div>
		`)
		@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
				<div class="text-xs font-semibold text-base-content/60">${MessageUtil.getMessage("poe.tab.items")}</div>
				<div class="text-xl font-semibold font-mono">${java.text.MessageFormat.format(countUnit, baseItems)}</div>
		`)
		@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
				<div class="text-xs font-semibold text-base-content/60">${MessageUtil.getMessage("poe.tab.tree")}</div>
				<div class="text-xl font-semibold">${hasTree ? treeReadyLabel : treeMissingLabel}</div>
		`)
		@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
				<div class="text-xs font-semibold text-base-content/60">${MessageUtil.getMessage("layout.menu.poe.atlas")}</div>
				<div class="text-xl font-semibold">${hasAtlas ? treeReadyLabel : treeMissingLabel}</div>
		`)
		${extraCards}
	</div>

	<!-- 실행 환경: 없으면 설치 안내 (아이콘 = ImageMagick, 빌드/시뮬레이터 = LuaJIT+PoB 소스) -->
	@template._components.card(bodyClass = "gap-2", cssClass = "", body = @`
			<%-- 데이터 산출물 인벤토리 — 갱신 후 무엇이 실제로 생성됐는지, 어떤 파일만 옛 버전으로 남았는지.
			     한 추출 스텝이 조용히 실패해도 이전엔 화면에 드러나지 않았다. --%>
			<h2 class="text-sm font-semibold text-base-content/70">${MessageUtil.getMessage("poe.admin.data.inventory")}</h2>
			<div class="text-2xs text-base-content/60 -mt-1">${MessageUtil.getMessage("poe.admin.data.inventory.hint")}</div>
			<%-- 파일 시각과 **API 가 읽은 시각**을 나란히 — 앱 밖에서 파이프라인을 돌리면 재기동 전까지 반영되지 않는다.
			     이게 안 보여서 2026-08-11 에 "재기동했더니 최적화 기준선이 -0.97% 움직인" 원인 추적에 시간을 썼다. --%>
			@if(dataLoadedAtEpochMs != null)
				<div class="text-2xs ${dataStaleInApi ? "text-warning" : "text-base-content/60"}" data-poe-dataload>
					${MessageUtil.getMessage("poe.admin.data.loadedat")}
					<span class="font-mono">${java.time.Instant.ofEpochMilli(dataLoadedAtEpochMs).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm"))}</span>
					@if(dataStaleInApi)
						· <span class="font-semibold">${MessageUtil.getMessage("poe.admin.data.stale.api")}</span>
					@endif
				</div>
			@endif
			<div class="grid gap-x-6 gap-y-1 grid-cols-[repeat(auto-fill,minmax(min(18rem,100%),1fr))] text-xs" data-poe-artifacts>
				@for(var a : artifacts)
					<div class="flex flex-wrap items-baseline gap-x-2 border-b border-base-200/60 py-0.5" data-artifact="${a.file()}">
						<span class="w-28 shrink-0 text-base-content/70">${MessageUtil.getMessage(a.labelKey())}</span>
						@if(!a.exists())
							<span class="badge badge-warning badge-sm">${MessageUtil.getMessage("poe.admin.data.missing")}</span>
						@else
							<span class="font-mono text-base-content/60">${String.format("%,d KB", a.sizeBytes() / 1024)}</span>
							<span class="ml-auto font-mono text-2xs text-base-content/60">${a.modifiedEpochMs() == null ? "" : java.time.Instant.ofEpochMilli(a.modifiedEpochMs()).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm"))}</span>
							@if(a.stale())
								<span class="badge badge-warning badge-sm shrink-0">${MessageUtil.getMessage("poe.admin.data.stale")}</span>
							@endif
						@endif
					</div>
				@endfor
			</div>

			<h2 class="text-sm font-semibold text-base-content/70">${MessageUtil.getMessage("poe.admin.env.title")}</h2>
			<div class="flex flex-wrap items-center gap-2 text-sm">
				<span class="w-40 text-base-content/60">${MessageUtil.getMessage("poe.admin.env.imagemagick")}</span>
				@if(imageMagickInstalled)
					<span class="badge badge-success badge-outline badge-sm">${MessageUtil.getMessage("poe.admin.env.ok")}</span>
				@else
					<span class="badge badge-warning badge-outline badge-sm">${MessageUtil.getMessage("poe.admin.env.missing")}</span>
					<code class="text-xs bg-base-200 rounded px-1.5 py-0.5">winget install ImageMagick.ImageMagick</code>
					<span class="text-xs text-base-content/60">${MessageUtil.getMessage("poe.admin.env.imagemagick.hint")}</span>
				@endif
			</div>
			<div class="flex flex-wrap items-center gap-2 text-sm">
				<span class="w-40 text-base-content/60">${MessageUtil.getMessage("poe.admin.env.engine")}</span>
				@if(engineAvailable)
					<span class="badge badge-success badge-outline badge-sm">${MessageUtil.getMessage("poe.admin.env.ok")}</span>
				@else
					<span class="badge badge-warning badge-outline badge-sm">${MessageUtil.getMessage("poe.admin.env.missing")}</span>
					<code class="text-xs bg-base-200 rounded px-1.5 py-0.5">winget install DEVCOM.LuaJIT</code>
					<span class="text-xs text-base-content/60">${MessageUtil.getMessage(engineHintKey)}</span>
				@endif
			</div>
	`)

	${extract}
</div>

@import gg.jte.Content
@import io.github.luversof.boot.context.support.MessageUtil
@param boolean isAuthenticated
@param boolean ko
@param Content header
@param String keyPrefix
@param boolean tierTabs
@param String quantLabelKey
@param int quantMax
@param int packMax
@param String pickHint
@param String modsUrl = null
@param String presetsUrl = null
@param String quantShort = null

<%-- 지도(PoE1) · 경로석(PoE2) 정규식 화면 본문. 같은 생성기(js/poe/regex.js)를 쓰는 두 화면이 거의 같은 마크업을 한 벌씩 들고 있었다(2026-12-13 하나로).
     keyPrefix: 두 게임이 문구가 다른 키(붙여넣기 · 이름 · 검색 칸 안내, 무리 크기, 묶기 안내)의 접두어 "poe" | "poe2" - 나머지는 poe.regex.* 를 함께 쓴다.
     tierTabs: 일반 · 17등급 탭(PoE1 지도만). modsUrl · presetsUrl · quantShort: 비우면 js 가 PoE1 기본값을 쓴다. --%>
<div id="poeRegex" class="space-y-4" data-authenticated="${isAuthenticated}" data-locale="${ko ? "ko" : "en"}"
	data-mods-url="${modsUrl}" data-presets-url="${presetsUrl}" data-quant-short="${quantShort}">
	${header}

	<%-- 결과 · 저장 · 조건을 한 덩어리로 상단에 붙인다 — 접두/접미 목록을 스크롤해도 바로 위까지 따라온다
	     (navbar 가 sticky top-0 h-16 이라 그 아래에). 저장 목록이 길어져도 화면을 다 덮지 않게 70vh 안에서 스크롤 --%>
	<div class="sticky top-16 z-30 -mx-4 px-4 pb-2 bg-base-100 space-y-4 max-h-[70vh] overflow-y-auto">
	<%-- 결과 정규식 --%>
	@template._components.card(cssClass = "", bodyClass = "p-3 space-y-2 block", body = @`
		<div class="flex flex-wrap items-center gap-2">
			<code id="poeRegexOut" class="flex-1 min-w-[min(16rem,100%)] rounded-lg bg-base-200 px-3 py-2 font-mono text-sm break-all select-all min-h-[2.5rem]"></code>
			<span id="poeRegexLen" class="text-xs font-mono text-base-content/60 whitespace-nowrap">0 / 250</span>
			<button id="poeRegexCopy" class="btn btn-sm btn-primary">${MessageUtil.getMessage("poe.common.copy")}</button>
			<button id="poeRegexReset" class="btn btn-sm btn-ghost">${MessageUtil.getMessage("poe.regex.reset")}</button>
		</div>
		<div id="poeRegexWarn" class="text-xs text-warning hidden"></div>
		<%-- 기존 정규식 역파싱 — 붙여넣으면 해당 모드를 자동 선택해 편집 가능 상태로 복원 --%>
		<div class="flex flex-wrap items-center gap-2">
			<input id="poeRegexImport" type="text" class="input input-sm input-bordered flex-1 min-w-[min(16rem,100%)] font-mono" placeholder='${MessageUtil.getMessage(keyPrefix + ".regex.import.placeholder")}' autocomplete="off" aria-label="${MessageUtil.getMessage("poe.regex.import.aria")}">
			<button id="poeRegexImportBtn" class="btn btn-sm">${MessageUtil.getMessage("poe.regex.import")}</button>
		</div>
		<div id="poeRegexImportNote" class="text-xs text-base-content/60 hidden"></div>
		<div id="poeRegexCustom" class="flex flex-wrap items-center gap-1 hidden"></div>
	`)

	<%-- 프리셋 저장/불러오기 --%>
	@template._components.card(cssClass = "", bodyClass = "p-3 space-y-2 block", body = @`
		<div class="flex flex-wrap items-center gap-2">
			<span class="text-sm font-semibold">${MessageUtil.getMessage("poe.regex.saved")}</span>
			<input id="poeRegexPresetName" type="text" class="input input-sm input-bordered w-48 max-w-full min-w-0" placeholder="${MessageUtil.getMessage(keyPrefix + ".regex.name.placeholder")}" maxlength="40" autocomplete="off" aria-label="${MessageUtil.getMessage("poe.regex.name.aria")}">
			<button id="poeRegexPresetSave" class="btn btn-sm btn-success">${MessageUtil.getMessage("poe.regex.save")}</button>
			<span id="poeRegexPresetEditing" class="badge badge-info badge-sm hidden"></span>
			<button id="poeRegexPresetNew" class="btn btn-xs btn-ghost hidden">${MessageUtil.getMessage("poe.regex.saveasnew")}</button>
			@if(!isAuthenticated)
				<span class="text-xs text-warning">${MessageUtil.getMessage("poe.regex.login")}</span>
			@endif
		</div>
		<div id="poeRegexPresets" class="flex flex-col gap-1"></div>
	`)

	<%-- 조건: (탭)/검색/임계값/옵션 --%>
	@template._components.card(cssClass = "", bodyClass = "p-3 space-y-3 block", body = @`
		<div class="flex flex-wrap items-center gap-2">
			@if(tierTabs)
				<div class="join" role="tablist">
					<button class="btn btn-sm join-item" data-regex-tab="normal">${MessageUtil.getMessage("poe.regex.tab.normal")}</button>
					<button class="btn btn-sm join-item" data-regex-tab="uber">${MessageUtil.getMessage("poe.regex.tab.t17")}</button>
				</div>
			@endif
			<input id="poeRegexSearch" type="search" class="input input-sm input-bordered w-full sm:w-64" placeholder="${MessageUtil.getMessage(keyPrefix + ".regex.search.placeholder")}" autocomplete="off" aria-label="${MessageUtil.getMessage("poe.regex.search.aria")}">
			<span id="poeRegexCount" class="text-xs font-mono text-base-content/60"></span>
			<label class="label cursor-pointer gap-1.5 py-0">
				<input id="poeRegexOnlyPicked" type="checkbox" class="checkbox checkbox-xs">
				<span class="label-text text-xs">${MessageUtil.getMessage("poe.regex.onlyPicked")}</span>
			</label>
			<label class="label cursor-pointer gap-1.5 py-0">
				<input id="poeRegexEnglish" type="checkbox" class="checkbox checkbox-xs">
				<span class="label-text text-xs">${MessageUtil.getMessage("poe.regex.english")}</span>
			</label>
		</div>
		<div class="flex flex-wrap items-center gap-2 text-sm">
			<label class="flex items-center gap-1.5">
				<span class="text-xs">${MessageUtil.getMessage(quantLabelKey)}</span>
				<input id="poeRegexQuant" type="number" class="input input-sm input-bordered w-20" min="1" max="${quantMax}" placeholder="-">
			</label>
			<label class="flex items-center gap-1.5">
				<span class="text-xs">${MessageUtil.getMessage(keyPrefix + ".regex.pack")}</span>
				<input id="poeRegexPack" type="number" class="input input-sm input-bordered w-20" min="1" max="${packMax}" placeholder="-">
			</label>
			<div class="join">
				<button class="btn btn-xs join-item" data-regex-combine="or">OR</button>
				<button class="btn btn-xs join-item" data-regex-combine="and">AND</button>
			</div>
			<span class="text-2xs text-base-content/60">${MessageUtil.getMessage(keyPrefix + ".regex.combine.hint")}</span>
		</div>
		<div class="text-2xs text-base-content/60">${pickHint}</div>
	`)

	</div>

	<%-- 모드 목록 (TS 렌더) --%>
	<div id="poeRegexList" class="grid gap-1.5 md:grid-cols-2 [&>*]:min-w-0"></div>
</div>

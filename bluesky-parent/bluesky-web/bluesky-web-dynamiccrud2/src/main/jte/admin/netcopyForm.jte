<%-- 망복사(설정) 고르기 레이어: 프로젝트 관리 화면의 "○○망으로 내보내기"(UDP-6625). 메뉴를 고르고 검사하면 받는 망이 검사한 결과(admin/netcopyResult)로 바뀐다 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import net.luversof.web.dynamiccrud2.admin.service.MenuService.ProjectNode

@param ProjectNode node
@param String target
@param String source
@param String publicKey

<form class="grid gap-4" hx-post="/admin/netcopy/prepare" hx-target="#netcopyPanel">
	<h2 class="font-semibold">${t("netcopy.title", target)}</h2>
	<p class="hint text-sm">${t("netcopy.help", target)}</p>
	<input type="hidden" name="target" value="${target}" />
	<div class="grid gap-3 max-h-[60vh] overflow-auto">
		<div class="font-semibold">${node.project().getName()} <span class="hint font-mono text-xs">/${node.project().getCode()}</span></div>
		@for(var mainMenuNode : node.mainMenus())
			<fieldset class="grid gap-1 pl-4 border-l border-base-300">
				<legend class="font-semibold text-sm">${mainMenuNode.mainMenu().getName()} <span class="hint font-mono text-xs">/${mainMenuNode.mainMenu().getCode()}</span></legend>
				@for(var menu : mainMenuNode.menus())
					<label class="flex items-center gap-2 text-sm">
						<input type="checkbox" class="checkbox" name="menu" value="${menu.getId().toString()}" checked />
						${menu.getName()} <span class="hint font-mono text-xs">/${menu.getCode()}</span>
					</label>
				@endfor
			</fieldset>
		@endfor
	</div>
	<%-- 받는 망은 이 망 공개 키로 서명을 확인한다 - 받는 망 설정 bluesky.dynamiccrud2.netcopy-sources.(이 망 이름).public-key 에 한 번 적는다 --%>
	<details class="text-xs">
		<summary class="hint cursor-pointer">${t("netcopy.publicKey", source)}</summary>
		<code class="block break-all select-all mt-1">${publicKey}</code>
	</details>
	<div class="flex gap-2 justify-end">
		<button type="button" class="btn btn-ghost" data-modal-close>${t("common.close")}</button>
		<button class="btn btn-primary">${t("netcopy.check")}</button>
	</div>
</form>

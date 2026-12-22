@import net.luversof.web.gate.util.CspNonceHolder
@import io.github.luversof.boot.context.support.MessageUtil
@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param boolean hideHamburger = false
<%-- 금액 숨김 토글은 금액을 가리는 화면(주식)에만 낸다(사용자 요청 2026-10-01: "상단 메뉴의 금액 숨김은 stock일 때 보이면 좋을 것 같아").
     게시판 · 가계부 · PoE 에는 가릴 금액(amount-value)이 없어 눌러도 아무 일이 없었다. --%>
@param boolean showHideAmounts = false

<%-- 오른쪽 영역의 글자 라벨(금액 숨김/로케일/사용자명)은 xl 부터 보인다.
     이 라벨들이 일찍 나오면 좌우 영역 합이 화면보다 넓어져 모든 페이지에 가로 스크롤이 생긴다
     (실측: 한국어 768px 에서 4px, 영어 1024px 에서 108px). 영어 라벨이 더 길어 기준을 xl 로 잡았다. --%>
<%-- 사이트 머리(배너 랜드마크). axe region: 랜드마크 밖 내용 56건의 대부분이 이 안이었다(2026-09-09). --%>
<header class="navbar bg-base-100/90 backdrop-blur sticky top-0 z-50 shadow-sm">
	<div class="navbar-start">
		@if(!hideHamburger)
		<div class="dropdown">
			<div tabindex="0" role="button" aria-haspopup="menu" aria-label="${MessageUtil.getMessage("common.label.menu")}" class="btn btn-ghost lg:hidden">
				<svg xmlns="http://www.w3.org/2000/svg" class="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
					<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M4 6h16M4 12h8m-8 6h16" />
				</svg>
			</div>
			<ul class="menu menu-sm dropdown-content bg-base-100 rounded-box z-1 mt-3 w-52 p-2 shadow">
				@for(var menuItem : net.luversof.web.gate.util.TemplateUtil.getMenuList("main"))
					@if(menuItem instanceof net.luversof.web.common.menu.domain.Menu m)
						@if(m.isDisplay())
							<li>
								<a class="${m.isCurrentMenu() ? "active font-semibold" : "hover:bg-base-200"}" href="${m.getUrl()}">
									${m.getName()}
								</a>
							</li>
						@endif
					@endif
				@endfor
			</ul>
		</div>
		@endif
		@template._components.body.navbar.start.title(profile = profile)
	</div>
	<div class="navbar-center hidden lg:flex h-full">
		<ul class="menu menu-horizontal px-1 h-full items-center gap-2">
			@for(var menuItem : net.luversof.web.gate.util.TemplateUtil.getMenuList("main"))
				@if(menuItem instanceof net.luversof.web.common.menu.domain.Menu m)
					@if(m.isDisplay())
						<li class="h-full flex items-center">
							<a class="font-medium px-4 py-2 rounded-none border-b-2 transition-colors duration-300 hover:duration-75 h-full flex items-center ${m.isCurrentMenu() ? "border-primary text-primary font-semibold" : "border-transparent hover:border-base-content/30 text-base-content/80 hover:text-base-content hover:bg-transparent"}" href="${m.getUrl()}">
								${m.getName()}
							</a>
						</li>
					@endif
				@endif
			@endfor
		</ul>
	</div>
	<div class="navbar-end gap-1">
		@if(showHideAmounts)
		<!-- 금액 숨김 토글 -->
		<label id="hideAmountsLabel" class="label cursor-pointer gap-1.5 px-2 py-1.5 rounded-full hover:bg-base-200 transition-colors" title="${MessageUtil.getMessage("layout.navbar.hideamounts.title")}">
			<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="currentColor" class="w-4 h-4 text-base-content/60" id="hideAmountsIcon">
				<path d="M3.53 2.47a.75.75 0 00-1.06 1.06l18 18a.75.75 0 101.06-1.06l-18-18zM22.676 12.553a11.249 11.249 0 01-2.631 4.31l-3.099-3.099a5.25 5.25 0 00-6.71-6.71L7.759 4.577a11.217 11.217 0 014.242-.827c4.97 0 9.185 3.223 10.675 7.69.12.362.12.752 0 1.113z" />
				<path d="M15.75 12c0 .18-.013.357-.037.53l-4.244-4.243A3.75 3.75 0 0115.75 12zM12.53 15.713l-4.243-4.244a3.75 3.75 0 004.243 4.243z" />
				<path d="M6.75 12c0-.619.107-1.213.304-1.764l-3.1-3.1a11.25 11.25 0 00-2.63 4.31c-.12.362-.12.752 0 1.114 1.489 4.467 5.704 7.69 10.675 7.69 1.5 0 2.933-.294 4.242-.827l-2.477-2.477A5.25 5.25 0 016.75 12z" />
			</svg>
			<%-- 글자는 2xl(1536px)부터. xl 부터 보이면 주식 화면 머리 막대가 1280px(한국어) · 1280~1440px(영어)에서 두 줄(71 -> 116px)이 되어
			     왼쪽 메뉴 첫 항목을 덮었다(실측 2026-10-01). 아이콘 · 토글 · 이름(aria-label) · title 은 그대로다. --%>
			<span class="text-xs font-medium hidden 2xl:inline text-base-content/60" id="hideAmountsText">${MessageUtil.getMessage("layout.navbar.hideamounts")}</span>
			<%-- 라벨 글자(#hideAmountsText)가 xl 아래에서 숨어 체크박스 이름이 사라진다(axe label, 375px 실측 2026-09-09) - 이름은 항상 준다. --%>
			<input type="checkbox" class="toggle toggle-xs toggle-primary" id="hideAmountsToggle" aria-label="${MessageUtil.getMessage("layout.navbar.hideamounts")}" />
		</label>
		@endif
		@template._components.body.navbar.end.profileArea(isAuthenticated = isAuthenticated, username = username, loginUrl = loginUrl)
		@template._components.body.navbar.end.locale()
		@template._components.body.navbar.end.components()
		@template._components.body.navbar.end.theme()
	</div>
	<script nonce="${CspNonceHolder.getNonce()}">
		document.addEventListener('DOMContentLoaded', function() {
			var toggle = document.getElementById('hideAmountsToggle');
			var label = document.getElementById('hideAmountsLabel');
			var icon = document.getElementById('hideAmountsIcon');
			var text = document.getElementById('hideAmountsText');
			if (!toggle) return;

			function applyToggleStyle(checked) {
				if (checked) {
					label.classList.add('bg-primary/10');
					icon.classList.replace('text-base-content/60', 'text-primary');
					if (text) { text.classList.replace('text-base-content/60', 'text-primary'); }
				} else {
					label.classList.remove('bg-primary/10');
					icon.classList.replace('text-primary', 'text-base-content/60');
					if (text) { text.classList.replace('text-primary', 'text-base-content/60'); }
				}
			}

			toggle.checked = localStorage.getItem('hideAmounts') === 'true';
			applyToggleStyle(toggle.checked);

			toggle.addEventListener('change', function(e) {
				if (e.target.checked) {
					document.documentElement.classList.add('hide-amounts');
					localStorage.setItem('hideAmounts', 'true');
				} else {
					document.documentElement.classList.remove('hide-amounts');
					localStorage.setItem('hideAmounts', 'false');
				}
				applyToggleStyle(e.target.checked);
			});
		});
	</script>
</header>
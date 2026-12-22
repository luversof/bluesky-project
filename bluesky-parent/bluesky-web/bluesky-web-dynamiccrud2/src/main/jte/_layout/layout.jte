@import net.luversof.client.user.util.UserUtil
@import net.luversof.client.user.config.ClientUserProperties
@import io.github.luversof.boot.context.ApplicationContextUtil

@param String title
@param gg.jte.Content content
@param gg.jte.Content sidebar = null
@param java.util.List<net.luversof.web.dynamiccrud2.admin.controller.Crumb> breadcrumb = null
@param String brand = null
@param String brandUrl = "/"
<%-- brandMenu: brand 자리에 대신 보일 것(사용 화면의 프로젝트 고르기, _components/projectSwitcher) --%>
@param gg.jte.Content brandMenu = null
@param boolean showUser = true
@param gg.jte.Content titleActions = null
<%-- titleAfter: 제목 바로 오른쪽(제목에 딸린 것 - 메뉴 관리 화면의 사용 화면 주소 링크). titleActions 는 줄 오른쪽 끝 --%>
@param gg.jte.Content titleAfter = null
<%-- stickyHead: 사이드바 화면에서 제목 아래, 제목과 함께 위에 붙어 있을 것(사용 화면의 검색 폼) --%>
@param gg.jte.Content stickyHead = null

!{var loggedIn = UserUtil.isAuthenticated();}
<%-- 관리 링크는 관리 권한이 있는 사용자에게만(메뉴 목록은 MenuPageService.visibleTree 가 메뉴 권한으로 거른다) --%>
!{var canManage = loggedIn && ApplicationContextUtil.getApplicationContext().getBean(net.luversof.web.dynamiccrud2.security.MenuAuthorizer.class).canManageSettings();}
!{var loginUrl =ApplicationContextUtil.getApplicationContext().getBean(ClientUserProperties.class).getLoginUrl();}
<%-- 지금 구역(상단 오른쪽 탭): /admin 아래면 관리, /guide 는 가이드. 사용 화면 · 전체 메뉴는 탭 없이 왼쪽 위치 줄이 보인다 --%>
!{var requestAttributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
!{var path = requestAttributes instanceof org.springframework.web.context.request.ServletRequestAttributes sra ? sra.getRequest().getRequestURI() : "";}
!{var section = !showUser ? null : path.startsWith("/admin") ? "admin" : path.equals("/guide") ? "guide" : null;}

<!DOCTYPE html>
<html lang="${net.luversof.web.dynamiccrud2.config.Msg.locale().getLanguage()}" data-theme-key="dc2-theme">
<head>
	<meta charset="utf-8" />
	<meta name="viewport" content="width=device-width, initial-scale=1" />
	<title>${title} · Dynamic CRUD 2</title>
	<%-- 테마는 그리기 전에 정한다(깜빡임 방지): 고른 값 → 없으면 운영체제 설정 --%>
	<script>
		(() => {
			let theme = null;
			try { theme = localStorage.getItem('dc2-theme'); } catch (e) {}
			document.documentElement.dataset.theme = theme || (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light');
			// 왼쪽 메뉴를 접어 두었으면 그리기 전에 접는다(js/ui.js [data-sidebar-toggle])
			let sidebar = null;
			try { sidebar = localStorage.getItem('dc2-sidebar'); } catch (e) {}
			if (sidebar === 'collapsed') document.documentElement.dataset.sidebar = 'collapsed';
			// 끌어서 정한 폭(js/ui.js [data-sidebar-resize] - 저장 키 = CSS 변수 이름): 사용 화면 왼쪽 메뉴(없으면 메뉴 이름에 맞춘다, aside 바로 뒤 스크립트) ·
			// 프로젝트 관리 목록 칸(없으면 16rem)
			for (const key of ['dc2-sidebar-w', 'dc2-admin-nav-w']) {
				let width = null;
				try { width = localStorage.getItem(key); } catch (e) {}
				if (width && +width > 0) document.documentElement.style.setProperty('--' + key, +width + 'px');
			}
		})();
		// 즐겨찾기(DMT2 12-03): [data-fav-list="저장 키"] 안 항목([data-fav-key])의 별을 누르면 맨 위 묶음([data-fav-group])에
		// 그 항목을 한 번 더 보인다 - 원래 자리 · 관리자가 정한 순서는 그대로. 이 브라우저에만(localStorage), 별을 단 순서대로.
		// 목록 바로 뒤 스크립트가 dc2Fav(목록)을 불러 그리기 전에 채운다(나중에 채우면 목록이 한 번 밀린다)
		window.dc2Fav = (list) => {
			let keys = [];
			try { keys = JSON.parse(localStorage.getItem(list.dataset.favList) || '[]'); } catch (e) {}
			const holder = list.querySelector('[data-fav-items]');
			const items = [...list.querySelectorAll('[data-fav-key]')].filter((item) => !holder.contains(item));
			holder.replaceChildren(...keys.map((key) => items.find((item) => item.dataset.favKey === key)).filter(Boolean).map((item) => {
				const copy = item.cloneNode(true);
				copy.querySelectorAll('[aria-current]').forEach((link) => link.removeAttribute('aria-current'));
				// 묶음에서는 어디 것인지(data-fav-context, 예: 메인 메뉴 이름)를 이름 아래 작게
				const link = copy.querySelector('a');
				if (item.dataset.favContext && link) {
					const where = document.createElement('span');
					where.className = 'fav-context';
					where.textContent = item.dataset.favContext;
					link.title = item.dataset.favContext + ' › ' + link.textContent.trim();
					link.append(where);
				}
				return copy;
			}));
			list.querySelector('[data-fav-group]').hidden = !holder.children.length;
			list.querySelectorAll('[data-fav-toggle]').forEach((star) => {
				const on = keys.includes(star.closest('[data-fav-key]').dataset.favKey);
				const label = on ? star.dataset.labelRemove : star.dataset.labelAdd;
				star.setAttribute('aria-pressed', String(on));
				star.setAttribute('aria-label', label);
				star.title = label;
			});
		};
		document.addEventListener('click', (event) => {
			const star = event.target.closest('[data-fav-toggle]');
			if (!star) return;
			event.preventDefault();
			const list = star.closest('[data-fav-list]');
			const key = star.closest('[data-fav-key]').dataset.favKey;
			let keys = [];
			try { keys = JSON.parse(localStorage.getItem(list.dataset.favList) || '[]'); } catch (e) {}
			keys = keys.includes(key) ? keys.filter((k) => k !== key) : [...keys, key];
			try { localStorage.setItem(list.dataset.favList, JSON.stringify(keys)); } catch (e) {}
			const inGroup = !!star.closest('[data-fav-items]');
			window.dc2Fav(list);
			// 묶음 안 별로 뺐으면 그 자리가 사라지므로 원래 자리의 별로 초점을 옮긴다
			const items = [...list.querySelectorAll('[data-fav-key]')].filter((item) => item.dataset.favKey === key);
			(inGroup ? items[items.length - 1] : items.find((item) => !item.closest('[data-fav-items]')))?.querySelector('[data-fav-toggle]')?.focus();
		});
	</script>
	<link href="/main.css" rel="stylesheet" />
	<link rel="icon" href="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 32 32'%3E%3Crect width='32' height='32' rx='7' fill='%230f766e'/%3E%3Ctext x='16' y='23' font-family='Arial,sans-serif' font-size='20' font-weight='700' text-anchor='middle' fill='white'%3ED%3C/text%3E%3C/svg%3E" />
	<script src="/webjars/htmx.org/dist/htmx.min.js"></script>
	<script src="/js/htmx-errors.js" defer></script>
	<script src="/js/ui.js" defer></script>
	<script src="/js/dc2.js" defer></script>
	<script src="/js/toggle.js" defer></script>
	<script src="/js/reorder.js" defer></script>
	<script src="/js/netcopy.js" defer></script>
</head>
<%-- 브라우저 스크립트(js/htmx-errors.js · ui.js)가 쓰는 문구. {0} 은 스크립트가 채운다(MessageFormat 을 거치지 않게 인자 없이 읽음) --%>
<body class="min-h-screen flex flex-col"
	data-msg-forbidden="${net.luversof.web.dynamiccrud2.config.Msg.t("js.forbidden")}" data-msg-failed="${net.luversof.web.dynamiccrud2.config.Msg.t("js.failed")}"
	data-msg-offline="${net.luversof.web.dynamiccrud2.config.Msg.t("js.offline")}" data-msg-pick="${net.luversof.web.dynamiccrud2.config.Msg.t("js.pick")}"
	data-msg-no-candidates="${net.luversof.web.dynamiccrud2.config.Msg.t("common.noCandidates")}">
	<header class="border-b border-base-300 bg-base-100">
		<nav class="px-4 md:px-6 min-h-14 py-2 flex flex-wrap items-center gap-x-4 gap-y-1 whitespace-nowrap">
			<a href="/" class="font-semibold">Dynamic CRUD 2</a>
			@if(brand != null)
				<span class="hint" aria-hidden="true">/</span>
				@if(brandMenu != null)
					${brandMenu}
				@else
					<a href="${brandUrl}" class="font-semibold hover:underline">${brand}</a>
				@endif
			@endif
			<span class="ml-auto flex items-center gap-3 text-sm">
				@template._components.appNav(current = section, showAdmin = canManage)
				<span class="h-5 border-l border-base-300" aria-hidden="true"></span>
				@template._components.localeToggle()
				@template._components.themeToggle()
				@if(!showUser)
				@elseif(loggedIn)
					<span class="hidden sm:inline">${UserUtil.getUsername()}</span>
					<form action="/logout" method="post">
						<button class="btn btn-sm btn-ghost">${net.luversof.web.dynamiccrud2.config.Msg.t("layout.logout")}</button>
					</form>
				@else
					<%-- 돌아올 주소는 지금 보는 화면(브라우저 주소) --%>
					<a id="login-link" class="btn btn-sm btn-ghost" href="${loginUrl}">${net.luversof.web.dynamiccrud2.config.Msg.t("layout.login")}</a>
					<script>
						document.getElementById('login-link').href = '${loginUrl}?redirectUrl=' + encodeURIComponent(location.href);
					</script>
				@endif
			</span>
		</nav>
	</header>
	@if(sidebar != null)
		<div class="grow w-full px-4 md:px-6 py-6 flex flex-col md:flex-row gap-6">
			<%-- 왼쪽 메뉴 접기 · 펼치기(DMT2 69e8830): 접으면 단추만 남는 띠로 줄어든다(폭 애니메이션, main.css .dc2-sidebar). 상태는 이 브라우저에 기억 --%>
			<aside class="dc2-sidebar shrink-0" aria-label="${net.luversof.web.dynamiccrud2.config.Msg.t("layout.sidebar")}">
				<button type="button" class="icon-btn dc2-sidebar-toggle" data-sidebar-toggle aria-controls="dc2-sidebar-body" aria-expanded="true"
					data-label-collapse="${net.luversof.web.dynamiccrud2.config.Msg.t("layout.sidebar.collapse")}" data-label-expand="${net.luversof.web.dynamiccrud2.config.Msg.t("layout.sidebar.expand")}"
					aria-label="${net.luversof.web.dynamiccrud2.config.Msg.t("layout.sidebar.collapse")}" title="${net.luversof.web.dynamiccrud2.config.Msg.t("layout.sidebar.collapse")}">
					<svg viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M10 3.5 5.5 8 10 12.5"/></svg>
				</button>
				<div id="dc2-sidebar-body" class="dc2-sidebar-body">${sidebar}</div>
				<%-- 폭 조절(DMT2 6390834): 오른쪽 경계를 끌면 폭이 바뀌고 이 브라우저에 기억, 두 번 누르면 이름에 맞춘 폭으로. 키보드는 ← → --%>
				<div class="dc2-sidebar-resize" data-sidebar-resize="dc2-sidebar-w" role="separator" aria-orientation="vertical" tabindex="0"
					aria-controls="dc2-sidebar-body" aria-label="${net.luversof.web.dynamiccrud2.config.Msg.t("layout.sidebar.resize")}" title="${net.luversof.web.dynamiccrud2.config.Msg.t("layout.sidebar.resize")}"></div>
			</aside>
			<script>
				// 끌어서 정한 폭이 없으면 가장 긴 메뉴 이름에 맞춘다(14rem ~ 18rem, 넘으면 줄바꿈) - 그리기 전에 정해 폭이 튀지 않게
				(() => {
					const root = document.documentElement;
					if (root.style.getPropertyValue('--dc2-sidebar-w')) return;
					const body = document.getElementById('dc2-sidebar-body');
					// 재느라 한 번 그린 폭(14rem)에서 맞춘 폭으로 애니메이션하지 않게, 정하는 동안은 폭 전환을 끈다(main.css [data-sidebar-resizing])
					root.dataset.sidebarResizing = '';
					body.style.width = 'max-content';
					const natural = Math.ceil(body.getBoundingClientRect().width);
					body.style.width = '';
					root.style.setProperty('--dc2-sidebar-w', Math.min(Math.max(natural + 8, 224), 288) + 'px');
					body.parentElement.offsetWidth;
					delete root.dataset.sidebarResizing;
				})();
			</script>
			<main class="grow min-w-0">
				<%-- stickyHead(사용 화면의 검색)는 세로 스크롤해도 위에 붙어 있다(.sticky-head). 제목(메뉴 이름)은 왼쪽 메뉴에서 눌린 것과 같아
				     화면에서는 빼고 화면 낭독기에만 둔다(DMT2 ed3997b - 목록을 한 화면에 더 보이게) --%>
				<div class="sticky-head">
					<h1 class="sr-only">${title}</h1>
					${stickyHead}
				</div>
				${content}
			</main>
		</div>
	@else
		<main class="grow w-full px-4 md:px-6 py-6">
			@if(breadcrumb != null)@template._components.breadcrumb(items = breadcrumb)@endif
			<%-- titleActions: 화면 제목 줄 오른쪽 끝 단추(화면 전체에 대한 동작 - 전체 설정 변경 이력, 메뉴의 변경 이력 · 복사 · 삭제) --%>
			@template._components.pageHeader(title = title, after = titleAfter, actions = titleActions)
			${content}
		</main>
	@endif
</body>
</html>

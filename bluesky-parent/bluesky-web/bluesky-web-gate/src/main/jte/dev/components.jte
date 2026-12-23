@import java.util.List
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

<%-- 공통 컴포넌트 견본(2026-12-04 사용자: "공통 컴포넌트를 확인할 수 있는 페이지"). bluesky-web-ui/components/ 의 클래스를
     파일 순서대로 한 벌씩 그린다 - 공통 CSS 를 고친 뒤 여기서 라이트 · 다크(머리글의 테마 단추)를 함께 본다.
     gate · dynamiccrud2 모두 전부 가져간다. 메뉴에는 없다(/dev/components 로 직접 연다).
     _components/ui 의 지표 카드(statCard · statStrip)와 그래프 | 표 배치(chartBesideTable · doughnutTable)도 맨 끝에 그린다.
     가짜 데이터만 쓰고, 개발용이라 문구는 한국어로만 둔다. 고르는 화면(후보 비교)은 /dev/ui-catalog. --%>
!{
	String box = "flex flex-wrap items-center gap-2 rounded-box border border-base-300/60 p-3";
}

@template._layout.stockLayout(
	pageTitle = "공통 컴포넌트",
	ctx = ctx,
	contentStock = @`
		<div class="space-y-8" data-component-gallery>
			@template._components.pageHeader(title = "공통 컴포넌트", description = "bluesky-web-ui/components/ 의 클래스를 파일마다 한 벌씩 그렸습니다. 공통 CSS 를 고친 뒤 라이트 · 다크로 확인합니다.")
			<nav aria-label="컴포넌트 목록" class="flex flex-wrap gap-2 text-sm">
				@for(var s : List.of(List.of("cmp-button", "button"), List.of("cmp-card", "card"), List.of("cmp-badge", "badge"), List.of("cmp-table", "table"), List.of("cmp-input", "label · input"), List.of("cmp-checkbox", "checkbox"), List.of("cmp-alert", "alert"), List.of("cmp-misc", "misc"), List.of("cmp-stat", "지표 카드"), List.of("cmp-chart", "그래프 | 표")))
					<a class="link link-hover" href="#${s.get(0)}">${s.get(1)}</a>
				@endfor
			</nav>

			<%-- ===== button.css ===== --%>
			<section aria-labelledby="cmp-button" class="space-y-3">
				<h2 id="cmp-button" class="text-lg font-semibold">button.css <code class="text-sm font-normal text-base-content/60">.btn</code></h2>
				<div class="${box}">
					<button type="button" class="btn">기본</button>
					<button type="button" class="btn btn-primary">primary</button>
					<button type="button" class="btn btn-neutral">neutral</button>
					<button type="button" class="btn btn-warning">warning</button>
					<button type="button" class="btn btn-error">error</button>
					<button type="button" class="btn btn-outline">outline</button>
					<button type="button" class="btn btn-ghost">ghost</button>
					<button type="button" class="btn btn-active">active</button>
					<button type="button" class="btn" disabled>disabled</button>
					<button type="button" class="btn" aria-busy="true">처리 중</button>
				</div>
				<div class="${box}">
					<button type="button" class="btn">기본 36px</button>
					<button type="button" class="btn btn-sm">btn-sm 32px</button>
					<button type="button" class="btn btn-xs">btn-xs 24px</button>
					<button type="button" class="btn btn-circle" aria-label="원형">+</button>
					<button type="button" class="btn btn-primary btn-sm">저장</button>
					<button type="button" class="btn btn-outline btn-error btn-sm">삭제</button>
				</div>
			</section>

			<%-- ===== card.css ===== --%>
			<section aria-labelledby="cmp-card" class="space-y-3">
				<h2 id="cmp-card" class="text-lg font-semibold">card.css <code class="text-sm font-normal text-base-content/60">.card · .card-body · .card-title · .card-actions</code></h2>
				<p class="text-sm text-base-content/70">바탕 · 엷은 선 · 그림자는 .card 하나로 끝납니다. 마크업에 bg-base-100 · border · shadow-sm 을 붙이지 않습니다.</p>
				<div class="grid gap-4 md:grid-cols-2">
					<div class="card">
						<div class="card-body">
							<h3 class="card-title">card-body (여백 24px)</h3>
							<p class="text-sm text-base-content/70">카드 본문 글자는 14px 입니다.</p>
							<div class="card-actions justify-end"><button type="button" class="btn btn-sm">취소</button><button type="button" class="btn btn-primary btn-sm">확인</button></div>
						</div>
					</div>
					@template._components.card(title = "_components/card (bodyClass p-4 · 여백 16px)", bodyClass = "p-4", cssClass = "", body = @`
						<p class="text-sm text-base-content/70">gate 화면이 쓰는 카드 컴포넌트입니다. dynamiccrud2 는 자기 _components/card 로 같은 모양(.card + p-4)을 냅니다.</p>
					`)
				</div>
			</section>

			<%-- ===== badge.css ===== --%>
			<section aria-labelledby="cmp-badge" class="space-y-3">
				<h2 id="cmp-badge" class="text-lg font-semibold">badge.css <code class="text-sm font-normal text-base-content/60">.badge</code></h2>
				<%-- 의미색은 -outline 이 없어도 옅은 바탕 + 색 글자, 꽉 찬 바탕은 neutral 하나. ghost 는 맨 .badge 와 같은 모양의 옛 이름(2026-12-17 unslop) --%>
				<div class="${box}">
					<span class="badge">기본</span>
					<span class="badge badge-primary">primary</span>
					<span class="badge badge-success">success</span>
					<span class="badge badge-warning">warning</span>
					<span class="badge badge-error">error</span>
					<span class="badge badge-info">info</span>
					<span class="badge badge-neutral">neutral</span>
				</div>
				<div class="${box}">
					<span class="badge badge-xs">badge-xs</span>
					<span class="badge badge-sm">badge-sm</span>
					<span class="badge">기본</span>
					<span class="badge badge-lg">badge-lg</span>
				</div>
			</section>

			<%-- ===== table.css ===== --%>
			<section aria-labelledby="cmp-table" class="space-y-3">
				<h2 id="cmp-table" class="text-lg font-semibold">table.css <code class="text-sm font-normal text-base-content/60">.table</code></h2>
				@for(var v : List.of("table", "table table-sm table-zebra"))
					<div class="card overflow-x-auto">
						<table class="${v}">
							<caption class="sr-only">${v} 견본</caption>
							<thead><tr><th scope="col">이름</th><th scope="col">분류</th><th scope="col" class="text-right">금액</th><th scope="col">상태</th></tr></thead>
							<tbody>
								<tr><td>견본 항목 하나</td><td>식비</td><td class="text-right tabular-nums">12,000</td><td><span class="badge badge-sm badge-outline badge-success">완료</span></td></tr>
								<tr><td>견본 항목 둘</td><td>교통</td><td class="text-right tabular-nums">3,400</td><td><span class="badge badge-sm badge-outline badge-warning">대기</span></td></tr>
								<tr><td>이름이 아주 긴 견본 항목 셋</td><td>기타</td><td class="text-right tabular-nums">150,000</td><td><span class="badge badge-sm badge-outline">-</span></td></tr>
							</tbody>
						</table>
						<p class="px-3 py-2 text-xs text-base-content/60"><code>${v}</code></p>
					</div>
				@endfor
				<%-- _components/ui/numberHeader: 정렬하지 않는 .data-table 표의 숫자 열 제목 + ⓘ. 칸이 좁아도 아이콘이 마지막 낱말에 붙어 있다 --%>
				<div class="card overflow-x-auto max-w-md">
					<table class="table data-table">
						<caption class="sr-only">numberHeader 견본</caption>
						<thead><tr><th scope="col">이름</th>@template._components.ui.numberHeader(label = "금액")@template._components.ui.numberHeader(label = "코스피200보다 더 번 돈", tip = "열의 뜻과 읽는 법을 제목 옆에 둡니다.")@template._components.ui.numberHeader(label = "연평균 수익률", tip = "제목이 두 줄이어도 아이콘은 글자 끝에 붙습니다.")</tr></thead>
						<tbody><tr><td>견본 항목 하나</td><td class="text-right tabular-nums">12,000</td><td class="text-right tabular-nums">+3,400</td><td class="text-right tabular-nums">+6.0%</td></tr></tbody>
					</table>
					<p class="px-3 py-2 text-xs text-base-content/60"><code>_components/ui/numberHeader</code></p>
				</div>
				<%-- _components/ui/tableCard: 카드 + 스크롤 래퍼 + 표 이름 + 빈 상태 + 아래 설명. 화면은 이것을 부른다 --%>
				<div class="grid gap-4 md:grid-cols-2">
					@template._components.ui.tableCard(title = "_components/ui/tableCard", note = "head 는 th 칸, rows 는 tr 줄만 넘깁니다. 표 이름은 카드 제목입니다.", cssClass = "", head = @`
						<th scope="col">이름</th><th scope="col" class="text-right">금액</th>
					`, rows = @`
						<tr><td>견본 항목 하나</td><td class="text-right tabular-nums">12,000</td></tr>
						<tr><td>견본 항목 둘</td><td class="text-right tabular-nums">3,400</td></tr>
					`)
					@template._components.ui.tableCard(title = "tableCard - empty", empty = true, columns = 2, emptyMessage = "이 기간에는 기록이 없습니다", emptyHint = "기간을 넓혀 보세요", cssClass = "", head = @`
						<th scope="col">이름</th><th scope="col" class="text-right">금액</th>
					`, rows = @``)
					@template._components.ui.tableCard(title = "tableCard - intro · foot", cssClass = "", intro = @`
						<p class="text-xs text-base-content/60 mb-3">intro 는 표 위, foot 은 합계 줄(tfoot)입니다.</p>
					`, head = @`
						<th scope="col">이름</th><th scope="col" class="text-right">금액</th>
					`, rows = @`
						<tr><td>견본 항목 하나</td><td class="text-right tabular-nums">12,000</td></tr>
						<tr><td>견본 항목 둘</td><td class="text-right tabular-nums">3,400</td></tr>
					`, foot = @`
						<tr class="border-t-2 border-base-content/20 font-semibold"><th scope="row">합계</th><td class="text-right tabular-nums">15,400</td></tr>
					`)
					@template._components.ui.tableCard(label = "tableCard - 제목 없음", cssClass = "overflow-x-auto", bodyClass = "p-0 gap-0", scrollClass = "", head = @`
						<th scope="col">제목 없이 꽉 찬 표</th><th scope="col" class="text-right">금액</th>
					`, rows = @`
						<tr><td>견본 항목 하나</td><td class="text-right tabular-nums">12,000</td></tr>
					`)
				</div>
			</section>

			<%-- ===== label.css · input.css ===== --%>
			<section aria-labelledby="cmp-input" class="space-y-3">
				<h2 id="cmp-input" class="text-lg font-semibold">label.css · input.css <code class="text-sm font-normal text-base-content/60">.form-control · .label-text · .input · .select · .textarea</code></h2>
				@for(var v : List.of("", "-sm"))
					<div class="flex flex-wrap items-end gap-3 rounded-box border border-base-300/60 p-3">
						<label class="form-control w-48"><span class="label-text">글자${v}</span><input type="text" class="input input${v} w-full" placeholder="입력" /></label>
						<label class="form-control w-48"><span class="label-text">달</span><input type="month" class="input input${v} w-full" value="2026-12" /></label>
						<label class="form-control w-48"><span class="label-text">고르기</span><select class="select select${v} w-full"><option>전체</option><option>하나</option></select></label>
						<label class="form-control w-48"><span class="label-text">사용 못 함</span><input type="text" class="input input${v} w-full" value="disabled" disabled /></label>
						<button type="button" class="btn btn-primary btn${v}">조회</button>
					</div>
				@endfor
				<div class="${box}">
					<label class="form-control w-48"><span class="label-text">고르기(사용 못 함)</span><select class="select w-full" disabled><option>전체</option></select></label>
					<label class="form-control w-48"><span class="label-text">여러 줄(사용 못 함)</span><textarea class="textarea w-full" rows="1" disabled>textarea</textarea></label>
				</div>
				<%-- 금액 입력(_components/ui/moneyInput): 입력하는 동안에도 세 자리마다 쉼표 --%>
				<div class="${box}">
					<label class="form-control w-48"><span class="label-text">금액</span>@template._components.ui.moneyInput(name = "demoWon", value = "1234567", min = "0")</label>
					<label class="form-control w-48"><span class="label-text">금액(소수)</span>@template._components.ui.moneyInput(name = "demoDecimal", value = "1234.56", decimal = true)</label>
				</div>
				<label class="form-control max-w-md"><span class="label-text">여러 줄</span><textarea class="textarea w-full" rows="2">textarea</textarea></label>
			</section>

			<%-- ===== checkbox.css ===== --%>
			<section aria-labelledby="cmp-checkbox" class="space-y-3">
				<h2 id="cmp-checkbox" class="text-lg font-semibold">checkbox.css <code class="text-sm font-normal text-base-content/60">.checkbox · .toggle</code></h2>
				<div class="${box}">
					<label class="flex items-center gap-2 text-sm"><input type="checkbox" class="checkbox" checked /> 고름</label>
					<label class="flex items-center gap-2 text-sm"><input type="checkbox" class="checkbox" /> 안 고름</label>
					<label class="flex items-center gap-2 text-sm"><input type="checkbox" class="toggle" checked /> 켬</label>
					<label class="flex items-center gap-2 text-sm"><input type="checkbox" class="toggle" /> 끔</label>
					<label class="flex items-center gap-2 text-sm"><input type="checkbox" class="checkbox" checked disabled /> 고름(사용 못 함)</label>
					<label class="flex items-center gap-2 text-sm"><input type="checkbox" class="toggle" checked disabled /> 켬(사용 못 함)</label>
				</div>
			</section>

			<%-- ===== alert.css ===== --%>
			<section aria-labelledby="cmp-alert" class="space-y-3">
				<h2 id="cmp-alert" class="text-lg font-semibold">alert.css <code class="text-sm font-normal text-base-content/60">.alert · .alert-icon</code></h2>
				<div class="space-y-2 rounded-box border border-base-300/60 p-3">
					<div role="alert" class="alert alert-error"><span>데이터를 불러오지 못했습니다.</span></div>
					<div role="alert" class="alert alert-warning"><span>값이 3일 전 것입니다.</span></div>
					<div role="status" class="alert alert-success"><span>저장했습니다.</span></div>
					<div role="note" class="alert alert-info"><span>안내 문구입니다. 길어지면 여러 줄로 내려가고, 앞 아이콘은 첫 줄에 맞춥니다. 안내 문구입니다. 길어지면 여러 줄로 내려갑니다.</span></div>
					<div role="note" class="alert"><span>색 변형 없는 .alert (중립)</span></div>
				</div>
			</section>

			<%-- ===== misc.css ===== --%>
			<section aria-labelledby="cmp-misc" class="space-y-3">
				<h2 id="cmp-misc" class="text-lg font-semibold">misc.css <code class="text-sm font-normal text-base-content/60">join · tabs · tooltip · loading · link</code></h2>
				<form class="join" onsubmit="return false">
					<input type="hidden" name="q" value="hidden 이 앞에 있어도 모서리가 둥글다" />
					<input type="month" class="input join-item" value="2026-12" aria-label="달" />
					<button type="submit" class="btn join-item">이동</button>
				</form>
				<div role="tablist" aria-label="탭 견본" class="tabs tabs-box w-full bg-base-200/70 p-1">
					<a role="tab" href="#cmp-misc" class="tab flex-1 tab-active" aria-selected="true">연도별</a>
					<a role="tab" href="#cmp-misc" class="tab flex-1" aria-selected="false">월별</a>
					<a role="tab" href="#cmp-misc" class="tab flex-1" aria-selected="false">항목별</a>
				</div>
				<div class="${box}">
					@template._components.ui.tooltip(text = "툴팁 글자", content = @`<span class="btn btn-sm">tooltip</span>`, focusable = true)
					<span class="loading loading-sm" aria-label="불러오는 중"></span>
					<a href="#cmp-misc" class="link link-hover">link link-hover</a>
				</div>
			</section>

			<%-- ===== _components/ui 의 지표 카드(대시보드 · 상세 · 가계부) ===== --%>
			<section aria-labelledby="cmp-stat" class="space-y-3">
				<h2 id="cmp-stat" class="text-lg font-semibold">지표 카드 <code class="text-sm font-normal text-base-content/60">statCard · statStrip · infoTip</code></h2>
				<p class="text-sm text-base-content/70">대시보드는 카드 격자, 상세 화면과 가계부는 statStrip 한 줄입니다. 부호는 원화 기호 앞에 두고, 0 에는 부호도 색도 붙이지 않습니다.</p>
				<div class="grid stat-card-grid gap-3 grid-cols-2 lg:grid-cols-4">
					@template._components.ui.statCard(label = "아이콘 · tip", value = "3억 2,178만", valueTitle = "321,780,000원", icon = "trend-up", tip = "용어의 뜻이나 계산 방식은 라벨 옆에 붙입니다.")
					@template._components.ui.statCard(label = "이익 · sub", value = "+1,234만", sub = "+12.3% · 원금 대비", tone = "text-profit")
					@template._components.ui.statCard(label = "손해 · subAmount", value = "-567만", subBefore = "작년 같은 기간 ", subAmount = "+89만", subAmountTone = "text-profit", tone = "text-loss")
					@template._components.ui.statCard(label = "href(카드 전체가 링크)", value = "12건", amount = false, href = "#cmp-stat")
				</div>
				@template._components.ui.statStrip(inline = true, content = @`
					@template._components.ui.statCard(label = "평가 금액", value = "12,000,000")
					@template._components.ui.statCard(label = "평가 손익", value = "+1,234,000", sub = "+11.5% · 보유 원가 대비", tone = "text-profit")
					@template._components.ui.statCard(label = "실현 손익", value = "0", sub = "이 기간에 판 적 없음")
				`)
			</section>

			<%-- ===== _components/ui 의 그래프 | 표 배치(가계부 통계 · 자산 현황) ===== --%>
			<section aria-labelledby="cmp-chart" class="space-y-3">
				<h2 id="cmp-chart" class="text-lg font-semibold">그래프 | 표 <code class="text-sm font-normal text-base-content/60">chartBesideTable · doughnutTable · chartCard</code></h2>
				<p class="text-sm text-base-content/70">넓은 화면(xl)에서 그래프와 표가 나란히 서고 그래프가 표 높이를 채웁니다. 도넛 옆 표는 lg 부터 도넛 칸 높이를 넘으면 안에서 스크롤하고, 줄 앞 색이 범례입니다.</p>
				<div class="grid gap-x-6 xl:grid-cols-2">
					@template._components.ui.chartCard(
						id = "cmp-chart-savings",
						title = "chartCard - 저축률 추이(선 · % 축, 빈 달은 끊김)",
						chart = @`<canvas data-bk-chart="bar" data-bk-data='{"percent":true,"labels":["1월","2월","3월","4월","5월","6월"],"series":[{"label":"저축률","type":"line","dashed":false,"values":[34,13,null,10,36,24]},{"label":"기간 저축률","type":"line","dashed":true,"values":[23,23,23,23,23,23]}]}' role="img" aria-label="저축률 추이 견본"></canvas>`)
					@template._components.ui.chartCard(
						id = "cmp-chart-stacked",
						title = "chartCard - 쌓은 막대 · tip · actions",
						tip = "그래프를 읽는 법은 제목 옆에, 보는 방식을 바꾸는 단추는 제목 줄 오른쪽에 둡니다.",
						actions = @`<div class="join" role="group" aria-label="보는 방식 견본"><button type="button" class="btn btn-xs join-item btn-primary" aria-pressed="true">금액</button><button type="button" class="btn btn-xs join-item btn-outline" aria-pressed="false">비중</button></div>`,
						chart = @`<canvas data-bk-chart="bar" data-bk-data='{"stacked":true,"labels":["1월","2월","3월","4월","5월","6월"],"series":[{"label":"식비","type":"bar","dashed":false,"values":[90,110,80,120,100,95]},{"label":"교통","type":"bar","dashed":false,"values":[40,35,50,45,30,40]},{"label":"기타","type":"bar","dashed":false,"values":[80,115,60,115,100,115]}]}' role="img" aria-label="쌓은 막대 견본"></canvas>`)
					@template._components.ui.chartCard(
						id = "cmp-chart-waterfall",
						title = "chartCard - 폭포(floating, 막대마다 색)",
						chart = @`<canvas data-bk-chart="bar" data-bk-data='{"floating":true,"labels":["시작","수입","지출","그 밖의 변화","끝"],"series":[{"label":"순자산 변화","type":"bar","dashed":false,"colors":[9,0,1,2,9],"values":[[0,1000],[1000,1300],[1300,1120],[1120,1170],[0,1170]]}]}' role="img" aria-label="폭포 견본"></canvas>`)
					@template._components.ui.chartCard(
						id = "cmp-chart-horizontal",
						title = "chartCard - 가로 막대(horizontal, 칸 이름이 길 때)",
						chart = @`<canvas data-bk-chart="bar" data-bk-data='{"horizontal":true,"percent":true,"labels":["전체","견본 커버드콜","견본 리츠"],"series":[{"label":"내 ETF","type":"bar","dashed":false,"color":1,"values":[-12,-22,8]},{"label":"지수","type":"bar","dashed":false,"color":0,"values":[12,-28,24]}]}' role="img" aria-label="가로 막대 견본"></canvas>`)
					@template._components.ui.chartCard(
						id = "cmp-chart-rebase",
						title = "chartCard - 기간 막대(rebase, 왼쪽 손잡이 = 0% 로 맞출 날)",
						chart = @`<canvas data-bk-chart="line" data-bk-data='{"rebase":"1월","percent":true,"labels":["1월","2월","3월","4월","5월","6월","7월","8월","9월","10월"],"series":[{"label":"먼저 오른 것","type":"line","values":[100,130,170,210,190,170,150,140,130,125]},{"label":"천천히 오른 것","type":"line","values":[100,101,103,104,106,108,109,111,112,114]},{"label":"늦게 상장","type":"line","values":[null,null,null,50,52,51,53,55,54,56]},{"label":"처음에 꺼 둔 것","type":"line","dashed":true,"off":true,"values":[100,98,97,99,103,107,110,115,121,126]}]}' data-legend-more="1개 더 비교" data-range-from="시작일" data-range-to="종료일" data-range-since="{0}부터" data-range-missing="그래프에 없는 것: {0}" role="img" aria-label="기간 막대 견본"></canvas>`)
					@template._components.ui.chartCard(
						id = "cmp-chart-empty",
						title = "chartCard - empty",
						empty = @`@template._components.emptyState(message = "이 기간에는 내역이 없습니다.", boxed = true, padding = "py-6")`)
				</div>
				@template._components.ui.chartBesideTable(
					chartId = "cmp-chart-flow",
					chartTitle = "chartBesideTable - 달별 수입 · 지출",
					chart = @`<canvas data-bk-chart="bar" data-bk-data='{"labels":["1월","2월","3월","4월","5월","6월"],"series":[{"label":"수입","type":"bar","dashed":false,"values":[320,300,340,310,360,330]},{"label":"지출","type":"bar","dashed":false,"values":[210,260,190,280,230,250]},{"label":"합계","type":"line","dashed":false,"values":[110,40,150,30,130,80]}]}' role="img" aria-label="달별 수입 · 지출 견본"></canvas>`,
					tableId = "cmp-chart-flow-table",
					tableTitle = "칸별 표",
					table = @`
						<table class="table data-table" aria-labelledby="cmp-chart-flow-table">
							<thead><tr><th scope="col">월</th><th scope="col" class="text-right">수입</th><th scope="col" class="text-right">지출</th><th scope="col" class="text-right">합계</th></tr></thead>
							<tbody>
								@for(var r : List.of(List.of("1월", "320", "210", "110"), List.of("2월", "300", "260", "40"), List.of("3월", "340", "190", "150"), List.of("4월", "310", "280", "30"), List.of("5월", "360", "230", "130"), List.of("6월", "330", "250", "80")))
									<tr><th scope="row" class="font-normal">${r.get(0)}</th><td class="text-right amount-value">${r.get(1)}</td><td class="text-right amount-value">${r.get(2)}</td><td class="text-right amount-value">${r.get(3)}</td></tr>
								@endfor
							</tbody>
						</table>
					`)
				@template._components.ui.doughnutTable(
					id = "cmp-chart-donut",
					title = "doughnutTable - 분류별(줄이 많아 표가 스크롤)",
					data = "{\"labels\":[\"식비\",\"교통\",\"주거\",\"통신\",\"문화\",\"의료\",\"교육\",\"경조사\",\"쇼핑\",\"기타\",\"여행\",\"보험\",\"선물\"],\"values\":[30,15,25,5,8,4,6,3,10,2,7,5,1]}",
					head = @`<tr><th scope="col">분류</th><th scope="col" class="text-right">금액</th></tr>`,
					rows = @`
						@for(var r : List.of(List.of("식비", "30"), List.of("교통", "15"), List.of("주거", "25"), List.of("통신", "5"), List.of("문화", "8"), List.of("의료", "4"), List.of("교육", "6"), List.of("경조사", "3"), List.of("쇼핑", "10"), List.of("기타", "2"), List.of("여행", "7"), List.of("보험", "5"), List.of("선물", "1")))
							<tr><td>${r.get(0)}</td><td class="text-right amount-value">${r.get(1)}</td></tr>
						@endfor
					`,
					foot = @`<tr><th scope="row">합계</th><td class="text-right font-semibold amount-value">121</td></tr>`)
				@template._components.ui.doughnutTable(
					id = "cmp-chart-donut-short",
					title = "doughnutTable - 줄이 적어도 합계는 맨 아래",
					data = "{\"labels\":[\"급여\",\"부수입\",\"이자\"],\"values\":[80,15,5]}",
					head = @`<tr><th scope="col">분류</th><th scope="col" class="text-right">금액</th></tr>`,
					rows = @`<tr><td>급여</td><td class="text-right amount-value">80</td></tr><tr><td>부수입</td><td class="text-right amount-value">15</td></tr><tr><td>이자</td><td class="text-right amount-value">5</td></tr>`,
					foot = @`<tr><th scope="row">합계</th><td class="text-right font-semibold amount-value">100</td></tr>`)
				@template._components.ui.doughnutTable(id = "cmp-doughnut-empty", title = "doughnutTable - 데이터 없음(empty)", data = "", empty = @`@template._components.emptyState(message = "이 기간의 내역이 없습니다.", boxed = true, padding = "py-6")`)
			</section>
		</div>
		@template.bookkeeping.fragments.charts()
	`
)

# 대시보드

주식 첫 화면. 현재 총 자산 카드, 최근 6개월 총자산 추이 미니 차트, 원금 대비 손익 · 실현 손익 · 누적 배당 · 종목 승률 카드, 올해 지표 카드(작년 같은 기간과 견준 줄), 최근 활동 · 다가올 배당 · 보유 비중 카드가 htmx 조각으로 차례로 뜬다.

## Sub-features

- `db-hero` 현재 총 자산 · 투자원금 · 총손익(ⓘ).
- `db-trend` 총자산 추이 미니 차트(`#dashboardTrendChart`, 청록 그라데이션 면) - 누르면 자산 성장으로.
- `db-cards` 지표 카드 8개(누적 4 · 올해 4, 올해 집계를 못 받으면 누적 4만) - 모두 `.stat-card.stat-card-link` 이고 누르면 상세로 간다.
- `db-lists` 최근 활동(이번 달 요약 `[data-month-summary]`) · 다가올 배당(최근 · 평균 합계, 매수 마감) · 보유 비중 카드.
- `db-core` "핵심" 태그 종목이 있으면 구성 분해 표(`[data-core-holding-split]`).

## How to get to it (user POV)

- 상단 메뉴 "주식" 또는 사이드바 "대시보드" -> `/stock`. `/stock/dashboard` 로 열어도 `/stock` 으로 넘어간다.

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨.

- **열기.** `node drive.cjs open --port 40199 --path stock/dashboard --out $E --name db-open --height 2400 --wait 9000`. `.txt` 에 "현재 총 자산" 이 있고 "불러오지 못했습니다" 가 없다.
- **조각 실패 없음.** `--eval "document.body.innerText.includes('불러오지 못했습니다')"` -> `false`. `true` 면 api-stock 연결 문제 - doctor 를 다시 본다.
- **카드 수 · 뼈대.** `--eval "[document.querySelectorAll('main .stat-card.stat-card-link').length,document.querySelectorAll('main .animate-pulse').length,!!document.querySelector('[data-month-summary]')]"` -> `[8, 0, true]`.
- **미니 차트.** `--eval "(()=>{const c=Chart.getChart('dashboardTrendChart');const d=c.data.datasets[0];return {border:d.borderColor,area:!!d.areaFill,fill:d.fill,points:d.data.length}})()"` -> `border` 가 `rgba(62, 159, 159, 1)`(자산 성장 평가액과 같은 색), `area true`.
- **카드 제목 · 구역 제목 크기.** `--eval "[...new Set([...document.querySelectorAll('main h2,main h3')].filter(h=>h.offsetParent).map(h=>(h.matches('[data-page-section],.section-title')?'S':h.matches('.card-title')?'C':'o')+getComputedStyle(h).fontSize))]"` -> 구역 `S15px`, 카드 `C15px`(둘이 같다). "핵심" 태그 종목이 있으면 구성 분해 표 제목 `o14px` 가 더 나온다.
- **차트 누르기.** `--wait 9000 --settle 5000 --eval "(()=>{const c=document.getElementById('dashboardTrendChart'),r=c.getBoundingClientRect();setTimeout(()=>c.dispatchEvent(new MouseEvent('click',{bubbles:true,clientX:r.x+r.width/2,clientY:r.y+r.height/2})),50)})()"` -> `.json` 의 `url` 이 `/stock/asset-growth`.
- **다크.** `--theme dark` 로 `db-open-dark`.
- **증거.** `db-open.png` · `db-open-dark.png` · eval `.json`.

## Gotchas

- 조각이 여러 개라 6초로는 일부가 아직 뼈대(회색 상자)일 수 있다 - 8초 이상. 조각 넷은 모두 열자마자 불러온다 - `--height 2400` 은 아래 카드까지 한 장에 담으려는 것이다. 뼈대가 남았는지는 `document.querySelectorAll('main .animate-pulse').length` 가 0 인지로 본다.
- 주소 `/stock/dashboard` 는 `/stock` 으로 바뀐다(최종 URL 로 판정할 때 주의).
- "금액 숨김" 토글이 켜져 있으면 금액이 흐리게 가려진다 - 이 프로필의 localStorage 설정이다.

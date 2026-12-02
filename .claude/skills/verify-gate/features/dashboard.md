# 대시보드

주식 첫 화면. 현재 총 자산 카드, 최근 6개월 총자산 추이 미니 차트, 원금 대비 손익 · 실현 손익 · 누적 배당 · 종목 승률 카드, 올해 지표 카드, 최근 활동 · 다가올 배당 · 보유 비중 카드가 htmx 조각으로 차례로 뜬다.

## Sub-features

- `db-hero` 현재 총 자산 · 투자원금 · 총 합산 수익(ⓘ).
- `db-trend` 총자산 추이 미니 차트(`#dashboardTrendChart`, 청록 그라데이션 면) - 누르면 자산 성장으로.
- `db-cards` 지표 카드(`.stat-card`)와 링크 카드(`.stat-card-link`, 누르면 상세).
- `db-lists` 최근 활동 · 다가올 배당 · 보유 비중 카드.

## How to get to it (user POV)

- 상단 메뉴 "주식" 또는 사이드바 "대시보드" -> `/stock/dashboard`(주소창은 `/stock` 이 된다).

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨.

- **열기.** `node drive.cjs open --port 40199 --path stock/dashboard --out $E --name db-open --wait 8000`. `.txt` 에 "현재 총 자산" 이 있고 "불러오지 못했습니다" 가 없다.
- **조각 실패 없음.** `--eval "document.body.innerText.includes('불러오지 못했습니다')"` -> `false`. `true` 면 api-stock 연결 문제 - doctor 를 다시 본다.
- **미니 차트.** `--eval "(()=>{const c=Chart.getChart('dashboardTrendChart');const d=c.data.datasets[0];return {border:d.borderColor,area:!!d.areaFill,fill:d.fill,points:d.data.length}})()"` -> `border` 가 `rgba(62, 159, 159, 1)`(자산 성장 평가액과 같은 색), `area true`.
- **카드 제목 · 구역 제목 크기.** `--eval "[...new Set([...document.querySelectorAll('main h2,main h3')].filter(h=>h.offsetParent).map(h=>(h.matches('[data-page-section],.section-title')?'S':h.matches('.card-title')?'C':'o')+getComputedStyle(h).fontSize))]"` -> 구역 `S15px`, 카드 `C16px`.
- **다크.** `--theme dark` 로 `db-open-dark`.
- **증거.** `db-open.png` · `db-open-dark.png` · eval `.json`.

## Gotchas

- 조각이 여러 개라 6초로는 일부가 아직 뼈대(회색 상자)일 수 있다 - 8초 이상.
- 주소 `/stock/dashboard` 는 `/stock` 으로 바뀐다(최종 URL 로 판정할 때 주의).
- "금액 숨김" 토글이 켜져 있으면 금액이 흐리게 가려진다 - 이 프로필의 localStorage 설정이다.

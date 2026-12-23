# 지수 비교

보유한 커버드콜 · 리츠 ETF 를 산 날 같은 돈으로 코스피200 을 샀다면 어땠을지 견준다. 결론 카드, 손익 막대와 표, 손익 흐름, 수익률 흐름(기간 단추), 기간별/연도별 수익률 표, 오를 때 · 내릴 때, 배당 변화가 한 화면에 차례로 있다. 서버가 한 번에 그린다(htmx 조각 없음).

## Sub-features

- `ic-summary` 결론 카드(`.stat-card`) - 전체 · 커버드콜 · 리츠. 두 종류를 다 가졌을 때만 "전체" 가 있다.
- `ic-money` 손익 막대(내 ETF · 코스피200)와 종목별 손익 표, 합계 줄.
- `ic-flow` 손익 흐름 차트.
- `ic-trend` 수익률 흐름 차트와 기간 단추(`[data-range-start]`: 6개월 · 12개월 · 2년 · 3년 · 5년), 선 끝 이름표, 범례.
- `ic-returns` 기간별 / 연도별 탭(`[data-panel-tab-group=indexReturns]`).
- `ic-follow` 코스피200 이 오르내릴 때의 움직임 표, `ic-payout` 배당 변화 표(`#indexPayout`, 배당 자료가 있을 때만).

## How to get to it (user POV)

- 사이드바 "지수 비교" -> `/stock/index-comparison`.

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨, 커버드콜 또는 리츠 ETF 를 하나 이상 보유(없으면 안내 상자만 나온다 - 실패로 보고).

- **열기.** `node drive.cjs open --port 40199 --path stock/index-comparison --out $E --name ic-open --full`. `.txt` 에 "코스피200을 샀을 때보다" 와 "종가 기준".
- **차트 셋.** 캔버스에 id 가 없다 - 제목 id 로 찾는다. `--eval "['indexMoneyChart','indexMoneyFlow','indexTrend'].map(id=>{const c=Chart.getChart(document.querySelector('[aria-labelledby='+id+'] canvas'));return [id,c.data.datasets.length,c.data.labels.length]})"` -> 앞의 둘은 계열 2개, `indexTrend` 는 종목 수 + 1.
- **기간 단추.** `--eval "(async()=>{const p=()=>Chart.getChart(document.querySelector('[aria-labelledby=indexTrend] canvas')).data.labels.length,b=[...document.querySelectorAll('[data-range-start]')],a=p();b[0].click();await new Promise(r=>setTimeout(r,1500));return [a,p(),b.find(x=>x.getAttribute('aria-pressed')==='true').innerText]})()"` -> 처음(12개월)보다 점이 줄고 켜진 단추가 `6개월`.
- **연도별 탭.** `--scroll "#indexReturns" --eval "document.querySelector('[data-panel-tab-group=indexReturns] [data-panel-tab=year]').click(); ['period','year'].map(k=>document.getElementById('indexReturns-'+k).offsetParent!==null)"` -> `[false, true]`.
- **좁은 폭 · 다크.** `--width 375 --theme dark --eval "document.documentElement.scrollWidth>innerWidth"` -> `false`.
- **증거.** `ic-open.png` · 차트 · 단추 eval `.json`.

## Gotchas

- `Chart.getChart('indexTrend')` 는 undefined 다 - 그 id 는 캔버스가 아니라 제목에 있다.
- 고른 탭은 localStorage(`panel-tab:indexReturns`)에 남는다 - 이 프로필 안에서만.
- 차트의 `config.type` 은 셋 다 `bar` 다(선 차트도 섞은 차트로 만든다) - 모양은 스크린샷으로 본다.

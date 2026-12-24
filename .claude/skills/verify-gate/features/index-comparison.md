# 주식 비교

보유한 커버드콜 · 리츠 ETF 를 산 날 같은 돈으로 코스피200 을 샀다면 어땠을지 견준다. 제목 옆 "배당 포함 | 배당 제외" 로 양쪽의 배당을 함께 넣거나 뺀다. 결론 카드, 배당 효과 표, 손익 막대와 표, 손익 흐름, 수익률 흐름(기간 단추), 기간별/연도별 수익률 표, 오를 때 · 내릴 때, 배당 변화가 한 화면에 차례로 있다. 서버가 한 번에 그린다(htmx 조각 없음).

## Sub-features

- `ic-dividends` "배당 포함 | 배당 제외" 링크(`?dividends=false`). 제외면 "시세·배당 나눠 보기" 와 "받은 배당" 열이 없다.
- `ic-summary` 결론 카드(`.stat-card`) - 전체 · 커버드콜 · 리츠 · 그 밖. 둘 이상의 종류를 가졌을 때만 "전체" 가 있다.
- `ic-effect` 배당 효과 표(`#indexDividendEffect`) - 배당을 넣은 자료와 뺀 자료의 기준일이 같을 때만.
- `ic-money` 손익 막대(내 ETF · 코스피200)와 종목별 손익 표, 합계 줄.
- `ic-flow` 손익 흐름 차트.
- `ic-trend` 수익률 흐름 차트와 기간 단추(`[data-range-start]`: 6개월 · 12개월 · 2년 · 3년 · 5년 중 자료가 되는 것, "모두 겹치는 기간" `[data-range-common]`), 기간 막대(`.range-bar`), 선 끝 이름표, 범례. 보유하지 않은 ETF 도 골라 겹쳐 본다(처음에는 꺼진 점선).
- `ic-returns` 기간별 / 연도별 탭(`[data-panel-tab-group=indexReturns]`), "미보유 ETF도 보기"(`[data-other-rows-toggle]`), "시세·배당 나눠 보기"(`[data-row-detail-toggle]`).
- `ic-follow` 코스피200 이 오르내릴 때의 움직임 표, `ic-payout` 배당 변화 표(`#indexPayout`, 배당 자료가 있을 때만).

## How to get to it (user POV)

- 사이드바 "주식 비교" -> 첫 탭 "내 주식 점검"(`/stock/index-comparison/check`). 이 문서는 둘째 탭 "지수 · 종목 비교"(`/stock/index-comparison`).

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨, 커버드콜 또는 리츠 ETF 를 하나 이상 보유(없으면 안내 상자만 나온다 - 실패로 보고).

- **열기.** `node drive.cjs open --port 40199 --path stock/index-comparison --out $E --name ic-open --full`. `.txt` 에 "코스피200을 샀을 때보다" 와 "종가 기준".
- **차트 셋.** 캔버스에 id 가 없다 - 제목 id 로 찾는다. `--eval "['indexMoneyChart','indexMoneyFlow','indexTrend'].map(id=>{const c=Chart.getChart(document.querySelector('[aria-labelledby='+id+'] canvas'));return [id,c.data.datasets.length,c.getVisibleDatasetCount()]})"` -> `indexMoneyChart` 2, `indexMoneyFlow` 4(내 ETF · 코스피200 과 배당 조건이 반대인 점선 둘, 반대쪽 자료가 없으면 2), `indexTrend` 는 전체가 1 + 보유 + 미보유이고 처음 보이는 것은 1 + 보유.
- **기간 단추.** `--eval "(async()=>{const p=()=>Chart.getChart(document.querySelector('[aria-labelledby=indexTrend] canvas')).data.labels.length,b=[...document.querySelectorAll('[data-range-start]')],a=p();b[0].click();await new Promise(r=>setTimeout(r,1500));return [a,p(),b.find(x=>x.getAttribute('aria-pressed')==='true').innerText]})()"` -> 처음(12개월)보다 점이 줄고 켜진 단추가 `6개월`.
- **배당 제외.** `--path "stock/index-comparison?dividends=false" --eval "[document.querySelector('a[aria-current=true][href*=index-comparison]').textContent.trim(),!!document.querySelector('[data-row-detail-toggle]'),Chart.getChart(document.querySelector('[aria-labelledby=indexMoneyFlow] canvas')).data.datasets.map(d=>d.label)]"` -> `"배당 제외", false`, 계열의 뒤 둘이 "(배당 포함)".
- **미보유 줄.** `--scroll "#indexReturns" --eval "(()=>{document.querySelector('[data-panel-tab=period]').click();const t=document.querySelector('#indexReturns-period [data-other-rows-toggle]'),n=()=>[...document.querySelectorAll('#indexReturns-period tr[data-other-row]:not([data-row-detail])')].filter(r=>r.offsetParent).length,a=n();t.click();const b=n();t.click();return [a,b]})()"` -> 0 에서 미보유 수로 는다.
- **연도별 탭.** `--scroll "#indexReturns" --eval "document.querySelector('[data-panel-tab-group=indexReturns] [data-panel-tab=year]').click(); ['period','year'].map(k=>document.getElementById('indexReturns-'+k).offsetParent!==null)"` -> `[false, true]`.
- **좁은 폭 · 다크.** `--width 375 --theme dark --eval "document.documentElement.scrollWidth>innerWidth"` -> `false`.
- **증거.** `ic-open.png` · 차트 · 단추 eval `.json`.

## Gotchas

- `Chart.getChart('indexTrend')` 는 undefined 다 - 그 id 는 캔버스가 아니라 제목에 있다.
- 고른 탭 · 미보유 줄 · 나눠 보기 · 켠 미보유 선은 localStorage(`panel-tab:indexReturns` · `stockViewChoice:indexReturnOthers` · `table-row-detail` · `chartPicked:indexTrend`)에 남는다 - 이 프로필 안에서만. 배당 제외는 주소에만 있다.
- "비교 자료를 불러오지 못했습니다" 이고 게이트 로그에 `index comparison load failed` 와 `Comparison.others() is null` 이 있으면 api-stock 이 게이트보다 옛 판이다 - SKILL.md Gotchas.
- 차트의 `config.type` 은 셋 다 `bar` 다(선 차트도 섞은 차트로 만든다) - 모양은 스크린샷으로 본다.

# 시뮬레이터

탭 네 개(`#simulatorTabs`): 지속가능성(기본) · 은퇴 계획 · 월배당 · 적립식 복리. 지속가능성은 가정(초기 보유 · 배당 · 지출 · 물가)을 넣으면 시나리오별로 연도별 수입 · 지출 흐름과 자산 변화 흐름 차트, 시나리오 비교, 연도별 표가 다시 계산된다. 지속가능성과 적립식 복리는 브라우저에서만 계산하고 입력을 localStorage 에 둔다. 은퇴 계획과 월배당은 서버가 실제 보유로 계산한다. **DB 에 쓰는 것은 은퇴 계획 "저장하고 계산", 월배당 "시뮬레이터 반영" · 시트 가져오기 · 비교표 순서 끌기(`[data-profile-order-handle]`)다.** 월배당의 목표 계산과 표 필터는 조회만 한다.

## Sub-features

- `sim-cashflow` 수입과 지출 흐름(`#stockSimulatorCashFlowChart`, 선 셋 - 연간 배당 · 연 소비 · 연간 수지 점선).
- `sim-asset` 자산 변화 흐름(`#stockSimulatorAssetChart`, 총 자산 넓은 띠 · 평가금액 · 현금 잔고 점선, 사건 표시선).
- `sim-scenario` 시나리오 단추(`#stockSimulatorScenarioList [data-scenario-id]`)로 차트가 그 시나리오가 된다.
- `sim-retirement` 은퇴 계획 탭(`[data-retirement-form]`, 결과 줄 `[data-retirement-year]`, 종목 매도 일정 `[data-sale-from]`).
- `sim-monthly` 월배당 탭: 요약(`#monthlyDividendResults`) · 매수 마감 · 적립 추천 · 비교표 · "목표 월배당까지"(`[data-monthly-goal]`).
- `sim-compound` 적립식 복리 탭의 쌓은 막대(`#stockCompoundGrowthChart`).

## How to get to it (user POV)

- 사이드바 "시뮬레이터" -> `/stock/simulator`.
- 화면 위 탭 링크(`aria-current="page"` 가 지금 탭)로 다른 도구. 주소는 `?tab=sustainability|retirement|monthly-dividend|compound`.

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨. 지속가능성 · 적립식 복리는 보유 데이터와 무관하다(저장된 입력이 없으면 기본 가정, 시나리오 하나).
- 은퇴 계획 · 월배당은 보유 종목과 api-stock 이 필요하다. 저장하는 단추(위 굵은 글씨)는 누르지 않는다.

- **열기.** `node drive.cjs open --port 40199 --path stock/simulator --out $E --name sim-open --scroll "#stockSimulatorAssetChart" --wait 5000`. 차트 두 개가 보인다.
- **선 모양.** `--eval "['stockSimulatorCashFlowChart','stockSimulatorAssetChart'].map(id=>{const c=Chart.getChart(id);return id+':'+c.data.datasets.map(d=>d.borderWidth+'/'+d.tension).join(',')+' legend='+c.options.plugins.legend.position})"` -> 선 `2/0`(총 자산 띠는 `6/0`), `legend=bottom`.
- **시나리오 바꾸기.** 기본값으로 돌린 뒤 복제하고 연 소비를 바꿔 두 시나리오를 한 실행 안에서 견준다. 저장된 입력은 끝에 되돌린다.
  `--eval "(()=>{const k='stock.dividendGrowthSimulator.v1',raw=localStorage.getItem(k),q=s=>document.querySelector(s),v=()=>{const c=Chart.getChart('stockSimulatorAssetChart');return [c.data.labels.length,Math.round(c.data.datasets[0].data.at(-1))]};q('#stockSimulatorResetStorage').click();const one=v();q('#stockSimulatorDuplicateScenario').click();const e=q('#stockSimulatorForm [name=annualSpending]');e.value='40000000';e.dispatchEvent(new Event('change',{bubbles:true}));const two=v();q('#stockSimulatorScenarioList [data-scenario-id]').click();const back=v();raw===null?localStorage.removeItem(k):localStorage.setItem(k,raw);return {one,two,back}})()"` -> `one` 과 `back` 이 같고 `two` 는 다르다.
- **적립식 복리.** `--path "stock/simulator?tab=compound" --scroll "#stockCompoundGrowthChart" --eval "Chart.getChart('stockCompoundGrowthChart').data.datasets.map(d=>d.stack)"` -> `["total","total"]`.
- **은퇴 계획.** `--path "stock/simulator?tab=retirement" --full --eval "[!!document.querySelector('[data-retirement-form]'),document.querySelectorAll('[data-retirement-year]').length]"` -> 저장한 계획이 있으면 `[true, 1 이상]`, 없으면 `[true, 0]`(정상).
- **월배당.** `--path "stock/simulator?tab=monthly-dividend" --full --eval "document.querySelector('#monthlyDividendResults')?.innerText.slice(0,80)"` -> "개요 · 등록 종목 수" 로 시작한다.
- **목표 월배당.** `--path "stock/simulator?tab=monthly-dividend" --scroll "#monthlyDividendGoal" --settle 1500 --eval "(async()=>{const q=s=>document.querySelector(s),r=()=>!!q('[data-monthly-goal-result],[data-monthly-goal-reached]');if(q('[data-monthly-goal-empty]'))return 'empty';const a=r();q('[data-monthly-goal-form] [name=goalMonthly]').value='3000000';q('[data-monthly-goal-form] [name=goalContribution]').value='1000000';q('[data-monthly-goal-form]').requestSubmit();await new Promise(d=>setTimeout(d,4000));return [a,r()]})()"` -> `[false, true]`(`empty` 면 저장한 월배당 자료가 없다).
- **증거.** `sim-open.png` · eval `.json`.

## Gotchas

- 지속가능성 · 적립식 복리 탭만 Chart.js 와 stock-charts.js 를 직접 불러온다. 은퇴 계획 · 월배당 탭에는 `Chart` 가 없다.
- `[data-scenario-id]` 는 시나리오마다 둘(목록 단추 · 비교 카드)이다 - 목록 단추는 `#stockSimulatorScenarioList` 안에서 찾는다.
- 은퇴 계획은 주식 DB 의 `RetirementPlan` 테이블이 있어야 한다. 없으면 "은퇴 계획을 불러오지 못했습니다" 만 나온다(`[false, 0]`) - 그 PC 에서는 "못 감 · 테이블 없음" 으로 보고한다.
- 입력값은 localStorage(`stock.dividendGrowthSimulator.v1` · `stock.compoundSimulator.v1`)에 남는다 - 이 프로필 안에서만. 사용자 Chrome 으로 대신 몰았다면 되돌린다.

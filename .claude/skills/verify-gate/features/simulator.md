# 시뮬레이터

배당 지속가능성 시뮬레이터. 가정(초기 보유 · 배당 · 지출 · 물가)을 넣으면 시나리오별로 연도별 수입 · 지출 흐름과 자산 변화 흐름 차트, 시나리오 비교, 연도별 표가 다시 계산된다. 탭으로 복리 계산기 등 다른 도구로 옮긴다. 계산은 브라우저에서만 하고 입력은 이 브라우저 localStorage 에 남는다(서버 저장 없음).

## Sub-features

- `sim-cashflow` 수입과 지출 흐름(`#stockSimulatorCashFlowChart`, 선 셋 - 연간 배당 · 연 소비 · 연간 수지 점선).
- `sim-asset` 자산 변화 흐름(`#stockSimulatorAssetChart`, 총 자산 넓은 띠 · 평가금액 · 현금 잔고 점선, 사건 표시선).
- `sim-scenario` 시나리오 단추(`[data-scenario-id]`)로 차트가 그 시나리오가 된다.
- `sim-compound` 복리 계산기 탭의 쌓은 막대(`#stockCompoundGrowthChart`).

## How to get to it (user POV)

- 사이드바 "시뮬레이터" -> `/stock/simulator`.
- 화면 위 탭 링크(`aria-current="page"` 가 지금 탭)로 다른 계산기.

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨. 보유 데이터와 무관하게 기본 가정으로 그려진다.

- **열기.** `node drive.cjs open --port 40199 --path stock/simulator --out $E --name sim-open --scroll "#stockSimulatorAssetChart" --wait 5000`. 차트 두 개가 보인다.
- **선 모양.** `--eval "['stockSimulatorCashFlowChart','stockSimulatorAssetChart'].map(id=>{const c=Chart.getChart(id);return id+':'+c.data.datasets.map(d=>d.borderWidth+'/'+d.tension).join(',')+' legend='+c.options.plugins.legend.position})"` -> 선 `2/0.25`(총 자산 띠는 `6/0.25`), `legend=bottom`.
- **시나리오 바꾸기.** `--eval "document.querySelectorAll('[data-scenario-id]')[1]?.click(); Chart.getChart('stockSimulatorAssetChart').data.datasets[0].data.slice(-1)[0]"` - 첫 시나리오로 연 값과 다르면 바뀐 것. 두 시나리오 값을 같은 실행 안에서 비교한다(단계마다 새 창이라 입력은 기본값으로 돌아오지 않고 이 프로필 localStorage 를 따른다).
- **증거.** `sim-open.png` · eval `.json`.

## Gotchas

- 이 화면은 Chart.js 와 stock-charts.js 를 직접 불러온다(다른 화면처럼 늦게 불러오지 않는다).
- 시나리오 두 번째가 없으면 `[data-scenario-id]` 가 하나뿐이다 - 그때는 시나리오 단계를 실패로 보고한다.
- 입력값은 localStorage 에 남는다 - 이 프로필 안에서만. 사용자 Chrome 으로 대신 몰았다면 되돌린다.

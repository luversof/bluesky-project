# 자산 성장

기간을 고르면 그 기간의 손익 요약과 자산 추이(총 평가액 선 · 투자원금 점선 · 수익/손실 면)와 쌓인 실현 손익과 배당 차트가 그 기간으로 다시 그려진다. 요약의 지표 설명은 제목 옆 ⓘ 툴팁에 있다.

## Sub-features

- `ag-period` 기간 단추(이번달 · 1개월 · 3개월 · 6개월 · 올해 · 1년 · 3년 · 전체 · 이전/다음)로 요약과 차트가 그 기간이 된다.
- `ag-summary` 기간 손익 금액 · 손익률, 수익률 셋, 기간 중 움직임, 평가손익 한 줄 - 설명은 각 제목 옆 ⓘ.
- `ag-chart` 자산 추이 차트: 청록 선(평가액) · 회색 점선(원금) · 원금 위 빨강 / 아래 파랑 그라데이션 면, 매수 ▲ · 실현 이익이 난 매도 ▼ 표시(손실 매도에는 없다), 최고 · 최저 주석.
- `ag-scale` 세로 눈금 일반 ↔ 로그 전환.
- `ag-profit` "쌓인 실현 손익과 배당" 차트(`#dividendChart`): 누적 실현 손익 선과 그 위 "실현 + 배당 합계" 선 - 두 선 사이가 배당이다.
- `ag-tabs` 표 탭(`[data-panel-tab]`: 월별 성과 · 종목별 기여 · 연도별 성과 · 연도별 세금·비용, 자료 있는 것만, 둘 이상일 때 탭 줄이 나온다)과 매매 내역.
- `ag-flow` "연도별 계좌 · 종목 손익"(`#yearly-profit-flow`): 쌓은 막대(`canvas[data-flow-series]`)와 표(`[data-flow-table]`). 고른 기간과 무관하게 전체 연도다. 손익이 있던 해가 둘 이상일 때만, 계좌 쪽은 손익 있는 계좌도 둘 이상일 때만 나온다.
- `ag-snapshot` 차트를 누르거나 날짜를 넣으면(`[data-holdings-snapshot-form]`) 그날의 보유.
- `ag-core` "핵심" 태그 종목이 있을 때만 핵심 보유 제외(`[data-exclude-core]`).

## How to get to it (user POV)

- 사이드바 "자산 성장" -> `/stock/asset-growth`.
- 대시보드 총자산 추이 미니 차트를 누르면 같은 화면.
- 기간은 화면 위 기간 단추 줄 또는 "상세 조회" 의 날짜 두 칸.

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨.
- 보유 이력이 6개월 이상 있다(없으면 차트가 비어 `ag-chart` 증명 불가 - 실패로 보고).

- **기간 6개월로 열기.** `node drive.cjs open --port 40199 --path "stock/asset-growth?rangeMode=6" --out $E --name ag-6m --full`. `ag-6m.txt` 에 "기간 손익" 과 기간 범위 날짜가 있다.
- **요약 ⓘ.** `node drive.cjs open ... --name ag-tip --hover "[role=note][aria-label]" --eval "[...document.querySelectorAll('main [role=note]')].slice(0,8).map(n=>n.getAttribute('aria-label').slice(0,30))"`. eval 결과에 기간 손익 · 수익률 설명 문구가 있고, 스크린샷에 말풍선이 보인다.
- **차트 모양.** `--scroll "#assetGrowthChart" --eval "(()=>{const c=Chart.getChart('assetGrowthChart');return c.data.datasets.map(d=>({label:d.label,border:d.borderColor,width:d.borderWidth,dash:d.borderDash,tension:d.tension,area:!!d.areaFill}))})()"`. 원금 `width 1.5 · dash [5,5]`, 평가액 `width 2 · area true · tension 0`(점 사이는 곧은 선).
- **그라데이션 면.** 같은 eval 에 `typeof Chart.getChart('assetGrowthChart').data.datasets[1].fill.above` 를 더한다 - `"object"`(CanvasGradient)면 그려진 뒤 면이 그라데이션이다.
- **손익과 배당.** `--scroll "#dividendChart" --eval "Chart.getChart('dividendChart').data.datasets.map(d=>d.label+' '+d.borderWidth+'/'+d.tension+' '+!!d.areaFill)"` -> `누적 실현 손익 2/0 true` · `실현 + 배당 합계 2/0 true`.
- **기간 단추.** `--settle 7000 --eval "[...document.querySelectorAll('.asset-range-btn')].find(b=>b.textContent.trim()==='1년').click()"` -> 스크린샷과 `.txt` 의 기간 범위(`[data-range-text]`)가 1년으로 바뀐다.
- **눈금 전환.** `--scroll "[data-chart-scale-for=assetGrowthChart]" --eval "document.querySelector('[data-chart-scale-for=assetGrowthChart] [data-chart-scale=logarithmic]').click(); Chart.getChart('assetGrowthChart').scales.y.type"` -> `"logarithmic"`. 끝나면 같은 방식으로 `linear` 를 눌러 되돌린다(이 프로필에 저장된다).
- **연도별 손익.** 요약보다 늦게 따로 불러온다. `--wait 10000 --scroll "#yearly-profit-flow" --eval "[...document.querySelectorAll('canvas[data-flow-series]')].map(c=>{const h=Chart.getChart(c);return [c.getAttribute('aria-label'),h.config.type,h.options.scales.y.stacked,h.data.labels.length]})"` -> 줄마다 `"bar", true, 2 이상`(6개월을 골라도 전체 연도).
- **다크.** 위 단계를 `--theme dark` 로 한 번 더. 격자 · 축 글자가 어두운 바탕에서 보이는지 스크린샷으로.
- **증거.** `ag-6m.png` · `ag-tip.png` · 차트 eval `.json` 들.

## Gotchas

- 주소에 `rangeMode=` 를 주지 않으면 이 프로필에 저장된 지난 기간으로 열린다.
- 차트는 htmx 조각 + 늦게 불러오는 Chart.js 라 `--wait` 를 6초 아래로 줄이면 `Chart.getChart` 가 undefined 다.
- 세로 눈금은 상한이 있다(큰 차트 11개, 낮거나 좁으면 더 적게) - 간격이 벌어져 위가 비지 않는지 축 범위(`scales.y.min/max`)도 함께 남겨 두면 회귀를 잡는다.
- 수익/손실 색은 한국 관례(빨강 = 수익, 파랑 = 손실)다. 반대로 보이면 결함이다.

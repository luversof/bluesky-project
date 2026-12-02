# 배당 내역

받은 배당과 다가올 배당을 본다. 다가올 배당 날짜 카드, 월별 배당 쌓은 막대(종목별 상위 8 + 기타), 비중 도넛과 범례, 기간 집계 · 수익률 분석 구역이 있고, 위에 구역 이동 막대가 있다.

## Sub-features

- `dv-upcoming` 다가올 배당 날짜 카드(최근 · 평균 금액).
- `dv-monthly` 월별 배당 막대(`#monthlyBarChart`, 쌓은 막대, 범례 아래).
- `dv-donut` 비중 도넛(`#donutChart`)과 HTML 범례(`#donutLegend`, 합 100.0%).
- `dv-nav` 구역 이동 막대(`[data-page-section-nav]`, 구역 제목 `[data-page-section]` 에서 만든다).
- `dv-tax` "종소세 신고" 탭.

## How to get to it (user POV)

- 사이드바 "배당 내역" -> `/stock/dividend`.
- 대시보드 "다가올 배당" 카드의 "배당 내역 →".

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨, 고른 기간에 배당이 있다(없으면 막대 대신 안내 문구 - 실패로 보고).

- **열기.** `node drive.cjs open --port 40199 --path "stock/dividend?rangeMode=6" --out $E --name dv-open --wait 8000`. `.txt` 에 "다가올 배당".
- **월별 막대.** `--scroll "#monthlyBarChart" --eval "(()=>{const c=Chart.getChart('monthlyBarChart');return {stacked:c.options.scales.x.stacked, series:c.data.datasets.length, radius:c.data.datasets[0].borderRadius, legend:c.options.plugins.legend.position, yTicks:c.scales.y.ticks.length}})()"` -> `stacked true · radius 2 · legend bottom · yTicks <= 6`.
- **도넛 범례 합.** `--scroll "#donutChart" --eval "[...document.querySelectorAll('#donutLegend .shrink-0')].reduce((s,e)=>s+parseFloat(e.textContent),0).toFixed(1)"` -> `"100.0"`.
- **구역 이동 막대.** `--eval "[...document.querySelectorAll('[data-page-section-nav] a')].map(a=>a.textContent.trim()).length"` -> 3 이상, 구역 제목 수와 같다.
- **증거.** `dv-open.png` · 막대 · 도넛 eval `.json`.

## Gotchas

- 도넛 범례 글자는 기간 · 묶음(종목별/계좌별) 단추에 따라 바뀐다 - 단추를 눌렀으면 그 상태를 함께 적는다.
- "최근 12개월 합" 선은 일부러 뺐다(2026-10-02) - 없어도 결함이 아니다.

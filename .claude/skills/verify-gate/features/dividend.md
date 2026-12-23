# 배당 내역

받은 배당과 다가올 배당을 본다. 다가올 배당 날짜 카드, 월별 배당 쌓은 막대(종목별 상위 8 + 기타), 비중 도넛과 범례, 기간 집계 · 수익률 분석 구역이 있고, 화면 탭 아래에 구역 이동 막대가 있다.

## Sub-features

- `dv-upcoming` 다가올 배당 날짜 카드(최근 · 평균 금액).
- `dv-monthly` 월별 배당 막대(`#monthlyBarChart`, 쌓은 막대, 범례 아래).
- `dv-donut` 비중 도넛(`#donutChart`)과 HTML 범례(`#donutLegend`, 합 100.0%).
- `dv-nav` 구역 이동 막대(`[data-page-section-nav]`, 보이는 `[data-page-section]` 에서 만든다 - 속성값이 있으면 제목 대신 그 글자. 구역이 셋 이상이고 본문이 창 높이의 2.5배를 넘을 때만 있다).
- `dv-tax` "세금 · 건보료" 탭(`/stock/dividend/tax`) - 연도별 신고 자료(`[data-tax-report]`)와 건강보험료(`[data-health-insurance]`).
- `dv-threshold` 올해 종합과세 기준(`[data-financial-income]`).
- `dv-calendar` 배당 달력(`[data-dividend-calendar]`) - 기간이 달력 한 달(또는 이번 달 1일~오늘)일 때만.
- `dv-detail` 늘고 준 종목 · 기간 집계 연/월 탭 · 수익률 분석 · 상세 목록.

## How to get to it (user POV)

- 사이드바 "배당 내역" -> `/stock/dividend`.
- 대시보드 "다가올 배당" 카드의 "배당 내역 →".

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨, 고른 기간에 배당이 있다(없으면 막대 대신 안내 문구 - 실패로 보고).

- **열기.** `node drive.cjs open --port 40199 --path "stock/dividend?rangeMode=6" --out $E --name dv-open --wait 8000`. `.txt` 에 "다가올 배당".
- **월별 막대.** `--scroll "#monthlyBarChart" --eval "(()=>{const c=Chart.getChart('monthlyBarChart');return {stacked:c.options.scales.x.stacked, series:c.data.datasets.length, radius:c.data.datasets[0].borderRadius, legend:c.options.plugins.legend.position, yTicks:c.scales.y.ticks.length}})()"` -> `stacked true · radius 2 · legend bottom · yTicks <= 6`.
- **도넛 범례 합.** `--scroll "#donutChart" --eval "[...document.querySelectorAll('#donutLegend .shrink-0')].reduce((s,e)=>s+parseFloat(e.textContent),0).toFixed(1)"` -> `"100.0"`.
- **구역 이동 막대.** `--eval "[...document.querySelectorAll('[data-page-section-nav] a')].map(a=>a.textContent.trim()).length"` -> 3 이상, 보이는 `[data-page-section]` 수와 같다.
- **계좌별 도넛.** `--scroll "#donutChart" --eval "(()=>{const t=g=>document.querySelector('[data-choice-tab=\x22dividendDonutGroup:'+g+'\x22]');t('account').click();const r=[t('account').classList.contains('tab-active'),[...document.querySelectorAll('#donutLegend .shrink-0')].reduce((s,e)=>s+parseFloat(e.textContent),0).toFixed(1)];t('stock').click();return r})()"` -> `[true, "100.0"]`. 끝에 종목별로 되돌린다.
- **달력.** `--path "stock/dividend?rangeMode=mtd" --scroll "[data-dividend-calendar]" --eval "document.querySelector('[data-dividend-calendar]')?.dataset.calendarMonth"` -> 이번 달 `yyyy-MM`.
- **세금 탭.** `--path stock/dividend/tax --name dv-tax --full --eval "[!!document.querySelector('[data-tax-report]'),!!document.querySelector('[data-health-insurance]'),document.querySelector('main').innerText.includes('불러오지 못했습니다')]"` -> `[true, true, false]`. 구역 막대는 없다(구역이 하나). **저장 단추는 누르지 않는다**(DB 쓰기).
- **증거.** `dv-open.png` · 막대 · 도넛 eval `.json`.

## Gotchas

- 도넛 범례 글자는 기간 · 묶음(종목별/계좌별) 단추에 따라 바뀐다 - 단추를 눌렀으면 그 상태를 함께 적는다. 고른 묶음은 localStorage(`stockViewChoice:dividendDonutGroup`)에 남아 다음 실행에도 적용된다.
- 세금 탭은 주식 DB 의 `TaxYearInput` 테이블이 있어야 한다. 없으면 "신고 자료를 불러오지 못했습니다" 만 나오고(`[true, false, true]`) 배당 내역의 종합과세 기준은 직접 더한 합으로 대신 그려진다 - 테이블이 없는 PC 에서는 "못 감 · 테이블 없음" 으로 보고한다.
- "최근 12개월 합" 선은 일부러 뺐다(2026-10-02) - 없어도 결함이 아니다.

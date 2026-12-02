# 자산 현황

지금 보유를 계좌별 · 종목별 표로 보여 준다. 머리글로 정렬하고, 행을 고르면 고른 행의 합계가 위에 나오며, 종목 이름 아래에 최근 6개월 종가 추이선이 있다.

## Sub-features

- `as-account` 계좌별 현황 표와 "보유 종목 보기" 펼침.
- `as-stock` 종목별 현황 표(`[data-asset-status-stock-table]`) - 수량 · 평단 · 평가 · 손익 · 실현 · 배당 · 합산 · 비중, 합계 줄.
- `as-sort` 머리글 단추(`[data-sort-key]`)로 정렬.
- `as-select` 행 선택(`[data-stock-selectable-row]`) -> 선택 합계.
- `as-spark` 종목 이름 칸의 6개월 추이선(`[data-sparkline]`, 빨강 오름 · 파랑 내림, 툴팁에 등락률 · 기간, 인쇄 숨김).

## How to get to it (user POV)

- 사이드바 "자산 현황" -> `/stock/analytics`.
- 대시보드 "보유 비중" 카드의 "자산 현황 →".

## Driving it with drive.cjs

Preconditions:

- `doctor ok`, 검증 프로필 로그인됨, 보유 종목이 하나 이상.

- **열기.** `node drive.cjs open --port 40199 --path stock/analytics --out $E --name as-open --scroll "[data-asset-status-stock-table]"`. `.txt` 에 "종목별 현황" 과 합계 줄이 있다.
- **추이선.** `--eval "(()=>{const s=[...document.querySelectorAll('[data-sparkline]')];return {rows:document.querySelectorAll('[data-asset-status-stock-table] tbody tr[data-sortable-row]').length, lines:s.length, first:s[0]&&s[0].getAttribute('aria-label'), tones:s.map(x=>x.className.match(/text-(profit|loss)/)?.[1]||'flat')}})()"`. `lines` 가 보유 행 수와 같고(못 받은 종목은 빠진다), `first` 가 `최근 6개월 종가 ±N% · 시작일 ~ 끝일`.
- **추이선 값 대조.** 첫 종목의 `stockItemId` 를 이름 링크 href 에서 꺼내 `https://dev.bluesky.local:40134/api/stockItem/<id>/priceHistory?startDate=<끝-6개월>&endDate=<끝>` 을 읽고, 첫 · 마지막 종가로 낸 등락률이 aria-label 과 같은지 본다.
- **툴팁.** `--hover "[data-sparkline]"` 스크린샷에 등락률 말풍선.
- **정렬.** `--eval "document.querySelector('[data-asset-status-stock-table] [data-sort-key=evaluationProfit]').click(); [...document.querySelectorAll('[data-asset-status-stock-table] tbody tr[data-sortable-row]')].map(r=>Number(r.dataset.evaluationProfit))"` -> 숫자 배열이 한 방향으로 정렬돼 있다.
- **인쇄에서 숨김.** `--eval "getComputedStyle(document.querySelector('[data-sparkline]')).display"` 은 화면에서 `inline-flex`. 인쇄 확인이 필요하면 Playwright `page.emulateMedia({media:'print'})` 를 쓰는 스크립트를 따로 써야 한다(drive.cjs 에 없음).
- **증거.** `as-open.png` · 추이선 eval `.json` · api-stock 대조 응답.

## Gotchas

- 이 표는 인쇄 지면 폭(782px) 한계라 열을 늘리면 인쇄 테스트가 깨진다 - 추이선이 이름 칸에 있는 까닭.
- 추이선 끝 날짜는 "오늘"(요청 존) 기준이라 시세 수집이 늦은 날은 며칠 전 종가로 끝난다.
- 행 선택은 localStorage 에 남는다(`selectionStorage`) - 이 프로필 안에서만.

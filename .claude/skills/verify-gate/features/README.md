# 게이트 주식 화면 검증 지도

게이트 주식 화면을 사용자처럼 열어 증명할 때 보는 곳이다. 먼저 이 색인을 읽고, 해당 화면 파일을 따라 몬다.

## 기본 전제

- `python control.py launch --run <run>` 으로 띄운 **검증 전용 인스턴스**(기본 `https://dev.bluesky.local:40199`)만 몬다. 공용 40122 는 몰지 않는다.
- `python control.py doctor` 가 `doctor ok` 다(api-stock 200 포함).
- 검증 프로필이 로그인돼 있다(`drive.cjs` 가 3 으로 끝나면 `node drive.cjs login`).
- 증거는 `~/.verify-gate/evidence/<run>/` 에 단계 이름으로 남긴다.
- 데이터는 로컬 api-stock 의 실제 사용자 데이터다 - 값이 아니라 구조 · 고정 문구 · 계산된 값으로 증명한다.

## 모는 규칙

- 경로는 사이드바 링크가 가는 주소 그대로(`--path stock/<화면>`, 앞 `/` 없이).
- 손잡이는 `data-*` 속성 · 캔버스 id · ARIA 이름. 화면 좌표 · DOM 순서 · 클래스 글자에 기대지 않는다.
- 차트는 `Chart.getChart('<캔버스 id>')` 로 설정을 읽고, 스타일은 `getComputedStyle` 의 계산된 값으로 본다.
- 클릭이 필요하면 `--eval "document.querySelector('<손잡이>').click(); <읽을 식>"` - 클릭 뒤 `--settle` 만큼 기다린 다음 캡처한다.
- 바꾼 화면 설정(기간 · 눈금 · 펼침)은 이 프로필 안에만 남는다. 다음 단계 전제와 다르면 주소에 기간을 준다.
- 매매 · 배당 입력, 관리 화면 단추는 누르지 않는다(실제 DB · KIS).

## 증명과 건너뜀 보고

- 단계마다 `.png` + `.json`(eval 값 · 콘솔 오류) 한 쌍. 콘솔 오류 0 을 확인한다.
- 라이트 · 다크, 필요하면 375px 폭.
- 값 대조가 필요하면 api-stock 원본(`https://dev.bluesky.local:40134/api/...`)을 따로 읽어 함께 남긴다.
- 못 간 길은 시도한 명령과 못 채운 전제를 적는다. 다른 길로 대신 열었으면 그 길로 보고한다.

## 화면 파일 형식

H1 제목과 한 문단 뒤에 H2 네 개를 이 순서로: `Sub-features` · `How to get to it (user POV)` · `Driving it with drive.cjs` · `Gotchas`.

## 화면

- [대시보드](./dashboard.md) - 총 자산 카드 · 총자산 추이 미니 차트 · 지표 카드 · 최근 활동 · 보유 비중.
- [자산 성장](./asset-growth.md) - 기간 고르기 · 기간 요약(ⓘ 툴팁) · 자산 추이 차트(그라데이션 면 · 눈금 전환) · 손익 분석 차트.
- [자산 현황](./asset-status.md) - 계좌별 · 종목별 현황 표, 정렬, 행 선택 합계, 종목별 6개월 추이선.
- [배당 내역](./dividend.md) - 다가올 배당 · 월별 배당 막대 · 비중 도넛 · 구역 이동 막대.
- [시뮬레이터](./simulator.md) - 지속가능성 시뮬레이터 차트 두 개 · 복리 계산 막대.

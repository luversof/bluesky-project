# 게이트 화면 밀도: 대시보드와 상세 화면 (2026-12-03)

## 왜

PC 화면에서도 숫자 카드(값 26px, 카드 하나에 숫자 하나)와 그래프(높이 256~384px)가 커서 한 화면에 담기는 정보가 적었다. 큰 화면은 한눈에 상태를 보는 대시보드에만 맞고, 나머지 화면은 정보를 간결하고 자세히 전하는 쪽이 낫다.

참고:

- Material Design "Applying density": 데이터가 많은 표 · 긴 입력 화면은 compact 밀도.
- Cloudscape "Content density", Shopify Polaris "Density": 데이터 중심 화면은 높은 밀도.
- Carbon 데이터 표: 줄 높이 32px 안팎.
- Tufte "Sparkline theory and practice": 큰 그래프 대신 표 안의 글자 크기 추세선.

## 정한 것

용어는 [GLOSSARY.md](../../GLOSSARY.md)를 따른다.

1. **대시보드**는 주식 대시보드(`stock/dashboard`)와 가계부 개요(`bookkeeping/overview`) 두 곳이다. 나머지 주식 · 가계부 화면은 **상세 화면**이다. PoE · 게시판은 대상이 아니다.
2. 상세 화면의 촘촘한 배치는 **PC 폭(lg, 1024px 이상)** 에서만 적용한다. 좁은 화면은 그대로다.
3. 밀도 스위치는 두지 않는다. 화면 종류로 정한다.
4. 레이아웃(`stockLayout` · `bookkeepingLayout`)의 `dashboard` 파라미터(기본 false)가 `<body data-density="compact">` 를 정한다. `main.css` 끝의 한 블록이 lg 이상에서 다음을 줄인다.
   - 카드 안쪽 여백(`p-4` · `p-5` → 12px 16px), 카드 안 간격(`gap-4` · `gap-5` → 12px), 구역 간격(`section.mb-6` → 16px).
   - 그래프 높이 상한 200px(그래프 틀마다 `chart-box`, 정사각 도넛은 `chart-box-square` 로 폭 200px). 예외: 자산 성장 큰 그래프(`chart-box-full`)는 원래 높이(450px) - 이벤트 표시가 많아 200px 이면 겹친다(사용자 선택 2026-12-03).
   - 공통 머리(2026-12-03 2차, 첫 화면 실측 뒤): 화면 제목 옆에 설명을 한 줄로(`page-header*`, 제목 18px), 가계부 기간 줄의 "시작 · 끝" 글자는 낭독 전용 + 두 달 칸 사이 `~`, 주식 날짜 줄(`date-range-bar`)과 접힌 상세 조회를 한 줄에(카드 본문처럼 세로 flex 부모면 그 부모를 줄바꿈 가로 flex 로). 1440px 에서 첫 표 줄이 가계부 22 ~ 50px, 주식 26 ~ 56px 올라갔다.
5. 상세 화면의 숫자 카드는 **요약 줄**(`_components/ui/statStrip`) 안에 넣는다. lg 이상 상세 화면에서는 테두리 하나 안의 한 줄("라벨 값 보조", 값 16px, 칸 사이 세로 줄)로 펴지고, 아이콘 칩은 빠진다. 상세로 가는 칸만 값에 밑줄이 생긴다. 좁은 화면에서는 지금의 숫자 카드 격자 그대로다. 안의 칸은 `statCard` 를 그대로 쓴다 - 좁은 화면을 바꾸지 않으려고.
6. **스파크라인**은 하나로 합쳤다. 좌표는 `util.Sparkline`(64x18, 점 48 개 상한, 값이 모두 같으면 가운데 가로선), 그림은 `_components/ui/sparkline`. 주식 자산 현황 · 가계부 자산 목록 · 가계부 분류별 표(여러 달일 때 "추이" 칸)가 쓴다.
7. 지키는 시험: `DensityConsistencyTest`.
   - `dashboard = true` 는 대시보드 두 화면만.
   - 대시보드 밖의 `statCard` 는 `statStrip` 안에, 숫자 카드 격자(`stat-card-grid`)를 직접 짜지 않는다.
   - 모든 `<canvas>` 는 `chart-box` 틀 안에.
   - 표 안 추이선(`<polyline>`)은 `ui/sparkline` 으로만.

## 하지 않은 것

- 표(`data-table`)는 이미 13px · 좁은 여백이라 그대로 둔다.
- 대시보드 화면은 바꾸지 않는다.

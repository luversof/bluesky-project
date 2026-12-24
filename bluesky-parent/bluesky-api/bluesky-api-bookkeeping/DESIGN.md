# 가계부(bookkeeping) 개편 설계

2026-11-03 합의. 1차 목표는 "편한 가계부" 수준의 웹 가계부.
옛 `bluesky-api-bookkeeping` 도메인과 게이트 bookkeeping 코드는 버리고 새로 만든다.

## 1. 범위

| 구분 | 내용 |
|---|---|
| 1차 | 수입·지출·이체 입력/수정/삭제, 대·소분류, 자산별 잔액, 월 달력·일별 목록, 월 합계, 분류 통계·12개월 추이, 월 시작일, 검색, 여러 가계부, 멤버 공유(초대 링크) |
| 2차 | 예산, 카드 할부·결제 예정액, 반복 내역, 즐겨찾기, CSV 가져오기·내보내기, 기준통화 환산(수동 월 환율 `BookFxRate`), OWNER 이양 |
| 보류 | 앱(앱 안에서 독립 실행·관리, 나중에 동기화해 웹에서 조회). 1차 API 는 앱을 고려하지 않는다 |
| 제외 | 문자·푸시 자동 입력, 사진 첨부, 잠금 |

## 2. 옛 구조를 버리는 이유

- 수입·지출을 숨은 `CONTRA_ASSET` 계좌와의 이체로 표현했다. 복식부기도 단식도 아니고, 지출 1건 검증에 조회 6번이 든다.
- `AssetType` 테이블과 `AssetTypeCode` enum 이 겹친다.
- 분류가 1단계뿐이다.
- 게이트 화면이 없다. 2025-12-31 에 옛 `bluesky-web-default` 화면을 지운 뒤 jte 로 옮기지 않았다.
- 게이트 클라이언트 5개 중 4개가 API 에 없는 경로를 부른다.
- 소유권 검사가 없다.
- 기존 데이터는 보존하지 않는다.

## 3. 결정 사항

### 공유·권한
- 소유와 공유는 `BookMember(book_id, user_id, role)` 로만 표현한다. `Book` 에는 user_id 가 없다.
- 역할은 OWNER, MEMBER 두 가지다.
  - OWNER 는 가계부당 1명이다. 가계부 삭제·설정·멤버 관리를 맡는다.
  - MEMBER 는 내역·자산·분류를 편집한다.
- 가계부 전체를 공유한다. 자산별 비공개는 없다.
- 멤버십·역할 검사는 API 가 요청마다 한다. 게이트는 세션 userId 를 `@RequestParam UUID userId` 로 넘기기만 한다(stock 과 같은 방식).
- 초대
  - OWNER 가 1회용 링크(`BookInvite`)를 발급한다. 7일 뒤 만료된다.
  - 링크를 받은 사람이 로그인한 상태에서 열면 MEMBER 로 추가된다.
  - api-user 에 이메일·username 조회 경로를 새로 열지 않는다.
- 멤버 나가기·추방
  - MEMBER 는 스스로 나갈 수 있다. OWNER 는 MEMBER 를 추방할 수 있다.
  - OWNER 는 나갈 수 없다. 가계부 삭제만 할 수 있다.
  - 나간 멤버가 쓴 내역은 남는다(`createdBy` 유지).
- 멤버 이름 표시는 api-user `findByIdIn` 으로 user id 를 username 으로 바꾼다. 게시판과 같은 방식이다.
- 동시 편집은 마지막 저장이 이긴다. 잠금은 없다.

### 통화·금액
- 통화는 자산마다 둔다(`Asset.currency`, ISO 4217). 가계부에는 기준통화(`Book.baseCurrency`)만 둔다.
- 내역 금액은 해당 자산의 통화를 따른다.
- 이체는 `toAmount` 를 둔다.
  - 통화가 같으면 `toAmount = amount` 로 강제한다.
  - 통화가 다르면 두 값을 따로 받는다.
- 금액 칼럼은 `NUMERIC(19,4)` 이다.
  - 입력값의 소수 자릿수는 `Currency.getDefaultFractionDigits()` 로 검증한다.
  - 금액은 0 보다 커야 한다. 부호는 `type` 이 정한다.
- 기준통화는 언제든 바꿀 수 있다. 1차에서는 표시용이다.
- 자산 통화는 내역이 하나라도 있으면 바꿀 수 없다.
- 1차 합계·통계는 통화별로 따로 낸다. 환산은 하지 않는다.

### 내역·잔액
- 단식 기록이다. `type` 은 INCOME, EXPENSE, TRANSFER 중 하나다.

  | type | asset_id | toAsset_id | category_id |
  |---|---|---|---|
  | INCOME | 받는 자산 | null | 수입 분류 |
  | EXPENSE | 나가는 자산 | null | 지출 분류 |
  | TRANSFER | 나가는 자산 | 받는 자산(≠ asset_id) | null |

- 잔액은 저장하지 않는다. 다음 식으로 계산한다.
  - `잔액 = openingBalance + Σ INCOME − Σ EXPENSE − Σ TRANSFER 나감(amount) + Σ TRANSFER 들어옴(toAmount)`
- 신용카드
  - 카드로 쓴 지출이 쌓여 잔액이 음수(부채)가 된다.
  - 결제는 은행에서 카드로 가는 이체로 기록한다.
  - 1차에는 `paymentDay` 만 둔다.
- 날짜는 `entryDate DATE` 와 `entryTime TIME`(선택)이다. 시간대는 없다.
- 월 범위
  - `monthStartDay` 는 1~28 이다.
  - 시작일이 25 이면 "11월" 은 10/25 ~ 11/24 다. 월 이름은 기간이 끝나는 달을 따른다.
- 내역에는 `createdBy`, `createdDate` 를 남긴다.

### 분류·자산·기본 데이터
- 분류는 `parent_id` 로 대·소 2단계로 고정한다. 3단계는 막는다.
- 내역은 소분류를 가리킨다. 소분류가 없는 대분류는 대분류를 직접 가리켜도 된다.
- 분류의 kind(INCOME/EXPENSE)는 내역 type 과 맞아야 한다.
  - 소분류의 kind 는 부모와 같아야 한다.
- 가계부를 만들 때 기본 데이터를 넣는다. 이름은 메시지 파일에서 꺼내 문자열로 저장하고, 이후 사용자가 고칠 수 있다.
  - 수입 분류: 급여·상여·이자·기타
  - 지출 분류: 식비·교통·생활·교육·문화·경조사·관리비·기타
  - 소분류는 없다.
  - 자산: "현금" 1개, 통화는 가계부 기준통화.
- 삭제
  - 내역이 있는 자산·분류는 `hidden=true` 로 숨기기만 한다.
  - 내역이 없으면 실제로 지운다.
  - 하위 분류가 있는 대분류도 숨김만 된다.
- 순서는 `displayOrder` 로 정하고 위/아래 단추로 바꾼다.

## 4. 스키마

명명은 기존 repo 관례를 따른다. 따옴표로 감싼 camelCase 이고, FK 칼럼은 `xxx_id` 다.
파일은 `src/main/java/net/luversof/api/bookkeeping/` 아래에 둔다.
- `schema-create-postgresql-bookkeeping.sql`: 최종 스키마
- `schema-alter-postgresql-bookkeeping.sql`: 옛 테이블 DROP 과 새 CREATE 묶음

실행은 사용자가 한다.

| 테이블 | 칼럼 |
|---|---|
| `Book` | id UUID PK, name, baseCurrency CHAR(3), monthStartDay SMALLINT(1~28), createdDate TIMESTAMPTZ |
| `BookMember` | book_id, user_id, role VARCHAR(10), joinedDate · PK(book_id, user_id) · idx(user_id) |
| `BookInvite` | token VARCHAR PK, book_id, createdBy, expiresAt TIMESTAMPTZ, usedBy UUID null, usedDate null |
| `Asset` | id, book_id, kind VARCHAR(20), name, currency CHAR(3), openingBalance NUMERIC(19,4), paymentDay SMALLINT null, displayOrder INT, hidden BOOL · idx(book_id) |
| `Category` | id, book_id, parent_id null, kind VARCHAR(10), name, displayOrder INT, hidden BOOL · idx(book_id) |
| `Entry` | id, book_id, type VARCHAR(10), entryDate DATE, entryTime TIME null, amount NUMERIC(19,4), toAmount NUMERIC(19,4) null, asset_id, toAsset_id null, category_id null, content VARCHAR(200), memo VARCHAR(1000) null, createdBy UUID, createdDate TIMESTAMPTZ · idx(book_id, entryDate), idx(asset_id), idx(toAsset_id), idx(category_id) |

- `Asset.kind` 는 CASH, BANK, CREDIT_CARD, DEBIT_CARD, INVESTMENT, REAL_ESTATE, LOAN, ETC 중 하나다. REAL_ESTATE(부동산, 2026-12-05)는 계산이 투자 · 기타와 같고 화면에서 따로 묶을 뿐이다. 편한가계부 그룹은 이름으로 종류에 대응하고(`Mmbak.GROUP_KIND`), 없는 이름은 ETC. DEBIT_CARD(체크카드)는 연결 계좌 `linkedAssetId`(같은 가계부의 BANK)를 가진다(9절).
- 금액은 `CHECK (amount > 0)` 로 막는다.
- type 별 칼럼 조합(이체 칼럼 · 분류 유무 · 자기 자신으로 이체 금지)은 DB `ck_entry_typeColumns` 로도 막는다. OWNER 1명은 부분 유니크 인덱스(`uk_bookMember_owner`)로 막는다.
- 같은 가계부 여부, 분류 kind 일치, 같은 통화 이체의 `toAmount = amount` 는 서비스에서 검증한다.
- FK 제약은 두지 않는다(repo 관례).

## 5. API

모든 요청은 `userId` query param 을 받는다. 멤버가 아니면 403, 역할이 모자라도 403 이다.
응답은 도메인 record 를 그대로 쓴다. 따로 계약을 두지 않는다.

| 경로 | 메서드 | 권한 | 내용 |
|---|---|---|---|
| `/api/books` | GET · POST | 로그인 | 내 가계부 목록(역할 포함) · 만들기(기본 데이터 포함) |
| `/api/books/{bookId}` | GET · PUT · DELETE | MEMBER · OWNER · OWNER | 조회 · 이름·기준통화·월 시작일 수정 · 전체 삭제 |
| `/api/books/{bookId}/members` | GET | MEMBER | 멤버 목록 |
| `/api/books/{bookId}/members/{memberUserId}` | DELETE | 본인 또는 OWNER | 나가기 · 추방 |
| `/api/books/{bookId}/invites` | POST | OWNER | 초대 링크 발급 |
| `/api/invites/{token}` | GET | 로그인 | 미리보기(가계부 이름, 만료 여부) |
| `/api/invites/{token}/accept` | POST | 로그인 | 수락 → MEMBER |
| `/api/books/{bookId}/assets` | GET · POST | MEMBER | 목록(잔액 포함, hidden 제외 선택) · 추가 |
| `/api/books/{bookId}/assets/{id}` | PUT · DELETE | MEMBER | 수정 · 삭제(내역 있으면 숨김) |
| `/api/books/{bookId}/assets/{id}/move` | POST `?direction=up\|down` | MEMBER | 순서 |
| `/api/books/{bookId}/categories` (`/{id}`, `/{id}/move`) | 자산과 같음 | MEMBER | 분류 |
| `/api/books/{bookId}/entries` | GET · POST | MEMBER | `?from&to&q&categoryId&assetId` 검색 · 추가 |
| `/api/books/{bookId}/entries/{id}` | PUT · DELETE | MEMBER | 수정 · 삭제 |
| `/api/books/{bookId}/stats/month` | GET `?month=2026-11` | MEMBER | 기간, 일별 수입·지출 합, 분류별 합(통화별) |
| `/api/books/{bookId}/stats/trend` | GET `?months=12` 또는 `?start&end` | MEMBER | 월별 수입·지출 합(통화별) |
| `/api/books/{bookId}/stats/categories` | GET `?start&end[&assetId][&q][&endDays]` | MEMBER | 월 · 분류 · 통화별 합(최대 240개월). `endDays` 를 주면 `end` 달은 앞에서 그만큼의 날만. `assetId` 는 은행이면 연결된 체크카드 내역까지, `q` 는 내용 · 메모 부분 일치 또는 금액 일치 |
| `/api/books/{bookId}/stats/balances` | GET `?start&end` | MEMBER | 달마다 그 달 끝의 자산별 잔액(은행은 연결된 체크카드 사용을 뺀다) |

- `q` 는 내용·메모를 부분 일치(`ILIKE`)로 찾는다.
- 기간 계산(`month` 를 `from~to` 로 바꾸는 일)은 API 가 `monthStartDay` 로 한 곳에서 한다.

## 6. 게이트 화면 (jte + htmx)

| 경로 | 화면 |
|---|---|
메뉴는 내역 / 통계 / 자산 / 설정 넷이다. 화면 구성은 `docs/design/bookkeeping-ui-v3.md`.

| 경로 | 화면 |
|---|---|
| `/bookkeeping` | 내 가계부 목록·만들기. 1권이면 바로 들어가고, 0권이면 만들기 화면 |
| `/bookkeeping/invite/{token}` | 초대 미리보기·수락 |
| `/bookkeeping/{bookId}` | 내역: 한 달(월 시작일 기준) 수입 · 지출 · 합계, 빠른 입력 줄, 검색(내용 · 메모 부분 일치 또는 같은 금액, 자동완성. 메모에서 찾았으면 그 둘레를 줄에 보인다) · 분류 · 자산 필터(여럿), 날짜별 목록 또는 달력, 예정 반복 내역 |
| `/bookkeeping/{bookId}/stats` | 통계: 월 \| 연. 요약 · 분류별 · 추이 · 표, 누르면 필터가 걸린 내역 |
| `/bookkeeping/{bookId}/assets` | 자산: 순자산 · 자산 · 부채, 12개월 추이, 종류별 자산 · 잔액, 자산 관리 |
| `/bookkeeping/{bookId}/settings/{tab}` | 설정: categories · plan(예산 · 반복 · 즐겨찾기) · fx · book · books. 데이터 탭은 `/import` · `/import/mmbak` |

- 구현 방식(2026-11-03, 6-1 · 6-2):
  - 화면은 서버가 다 그리고, 쓰기는 일반 폼 POST 뒤 월 화면으로 돌려보낸다(PRG). 실패 사유는 플래시로 보여 준다(`StockViewSupport.failureMessage`).
  - 모달은 `?new=1` · `?edit=<entryId>` 로 서버가 열어 그린다. 종류 버튼은 같은 모달을 그 종류로 다시 여는 링크다. JS 는 없다.
  - 이 게이트는 daisyUI 플러그인을 쓰지 않는다(`main.css` 가 컴포넌트를 직접 정의하고, modal 은 없음). 그래서 모달은 유틸리티로 그렸다. 새 유틸리티 클래스를 쓰면 `npm run build:css` 로 `static/main.css` 를 다시 만든다.
  - 금액에는 색을 박지 않고 부호(+ 수입, - 지출)로 가른다(`AmountColorConventionTest`). 수입 · 지출 구분은 라벨과 유형 배지로 한다.
  - 문구는 `bookkeepingUiMessage(_ko).properties` 에 둔다(`spring.messages.basename` 에 추가). 렌더 · 도우미 시험은 `BookkeepingScreenTest`.
  - 실패는 리다이렉트 + 플래시로 넘기지 않고 그 자리에서 다시 그린다(400 등). 게이트 세션 저장소(api-user `createSession`)가 지운 속성을 지우지 않아 플래시가 계속 남았다(2026-11-03 실측). 이 저장소 문제는 별도 작업으로 고쳤다(미배포).
- 6-3 자산(`BookkeepingAssetViewController`, `AssetGroups`, `NetWorthView`, `assets.jte`, 2026-12-04 v3): 위에 이번 달 끝 순자산 · 자산 · 부채(`BookkeepingStatsLoader` 의 지난달 · 이번 달 잔액 · 환율로 계산, 체크카드 이번 달 사용액도 이 두 달 잔액), 아래에 종류별 묶음 · 통화별 소계, 숨긴 자산은 접어 둔다. 자산을 누르면 내역의 자산 필터. 자산 추가 · 수정 · 삭제 · 순서는 이 화면(`assetEditor`, POST 뒤 `/assets` 로 PRG, 수정 줄은 `?editAsset=`). 추이 그래프 · 자산별 추이선은 2026-12-05 에 빼고 통계의 자산 현황으로 옮겼다.
- 6-5 내역 · 통계(2026-12-04 v3, 개요 · 분석 · 자산 추이를 없앴다):
  - 내역(`BookkeepingViewController`, `month.jte`, `entries.jte`, `entrySearch.jte`): 한 달 단위. 검색어(`q`)가 있으면 전체 기간을 찾고 월 이동을 숨긴다. 분류 · 자산 필터는 여러 개(`categoryId` · `assetId` 반복 파라미터)이고 칩으로 보인다. 자동완성은 게이트 `/{bookId}/suggestions` → api `/entries/suggestions`(내용 · 메모, 많이 쓴 순). 달 고르기의 연도 범위는 api `/entries/first-date` 부터.
  - 내역 보충(2026-12-24):
    - 저장 · 삭제 뒤에는 보던 화면(달력 · 고른 날 · 여러 달 · 필터)으로 돌아간다(`Back`). 넣은 날짜가 보던 기간 밖이면 그 달로 가고, 필터에 안 맞는 새 내역이면 필터를 푼다.
    - 자산을 골라 보면 통장처럼 이체에 부호를 붙이고 줄마다 잔액, 위에 기간 전 잔액 · 이체 · 기간 끝 잔액을 보인다(`AssetLedger`). 여럿이면 합치고 그 사이 이체는 0. 카드가 있거나, 통화가 섞이거나, 검색 · 분류 · 날짜 조건이 있으면 보이지 않는다.
    - 달력에서 고른 날은 다시 누르거나 제목 옆 칩으로 푼다. 빠른 입력 날짜는 고른 날을 따른다.
  - 지우기 폼은 먼저 묻는다: 공통 `data-confirm`(`common.ts`) 또는 두 단계. `BookkeepingDeleteConfirmGuardTest` 가 빠진 폼을 잡는다.
  - 통계(`BookkeepingStatsViewController.stats`, `StatsView`, `stats.jte`): 월별(`?year=`, 그 해 1~12월, `Period.Unit.MONTH`)과 연별(`?mode=year`, 첫 내역의 해 ~ 올해, `Period.Unit.YEAR`). 자료는 api `/stats/categories` 한 번이고 추이 · 분류 × 칸 표도 거기서 만든다. 월별만 전년 대비와 예산(월 예산 × 지난 달 수, `StatsView.Budgets.times`). 달 칸은 그 달의 내역, 해 칸은 그 해의 월별 통계로 간다.
  - 통계 검색 · 필터(2026-12-05): 내역과 같은 `SearchFilter` · `entrySearch.jte`. 검색어 · 자산(`assetId` 반복)은 api `/stats/categories?assetId=&q=` 가 거르고(자산마다 `AssetService.balanceSources` 를 합친다, 모르는 자산은 `INVALID_REQUEST`), 분류는 게이트가 고른 분류와 그 소분류의 줄만 남긴다(`byCategory`). 조건이 걸리면 예산 열을 뺀다. 탭 · 해 이동 · 칸 링크가 조건을 들고 간다.
  - 자산 현황(`?mode=balance`, `statsBalance.jte`, `BalanceScreen`): 월말(`&year=`, 그 해 1월 ~ 이번 달) · 연말(`&unit=year`, `Period.Unit.YEAR`, 첫 내역의 해 ~ 이번 달). api `/stats/balances` 의 월말 잔액을 `NetWorthView` 로 칸 끝 시점 값(총 자산 · 부채 · 순자산 · 종류별 부호 있는 합)으로 묶는다. 자산 필터만 쓴다.
  - 옛 주소(`/overview` · `/analysis` · `/networth` · `/cashflow` · `/report`)는 넘기지 않는다.
  - 차트 데이터는 canvas `data-bk-data`(JSON)로 싣고 nonce 인라인 스크립트가 Chart.js(`/js/vendor/chart.umd.min.js`)로 그린다. 표가 키보드 경로다.
- 6-4 설정(`BookkeepingSettingsViewController`, `settings.jte` + `settingsTabs`): 탭마다 주소(`/settings/{categories|plan|fx|book|books}`, 모르는 탭은 404), 탭이 쓰는 자료만 부른다. 환율 저장은 `POST /settings/fx`. 성공은 `?notice=saved|deleted|hidden` 으로 같은 탭에 PRG, 수정 줄은 `?editCategory=`. 초대 링크는 만든 직후 한 번만 보인다. 멤버 이름은 `BoardUserInfoService.fetchUsernames`. 가계부 삭제는 확인 칸 필수, 삭제 · 나가기 뒤엔 `/bookkeeping`.
- 내역 입력·수정은 수입/지출/이체 탭이 있는 모달 하나로 한다.
  - 날짜는 오늘 또는 달력에서 고른 날로 채운다.
  - "저장 후 계속 입력" 단추를 둔다.
  - 삭제는 모달 안 단추로 한다.
- 기존 게이트 관례를 따른다: `_components/ui`, 테마 light/dark, 구역 교체 방식, Chart.js.
- 상단 메뉴의 가계부는 노출한다. `/bookkeeping` 화면이 들어가는 단계에서 application.properties 의 숨김을 푼다.
- 옛 게이트 bookkeeping 코드는 지운다: httpexchange 5개, domain, constant(`EntryGroupType` 등), `BookkeepingApiController`, 기존 시험(2026-11-03 완료).
  - devcheck(`BookkeepingDevCheckController`)는 새 클라이언트로 다시 써서 남겼다. 게이트 → API 연결을 확인하는 데 쓰고, `WriteEndpointUserGuardTest` 가 `bookkeeping/controller` 폴더를 훑기 때문이기도 하다.
  - 새 클라이언트는 `httpexchange/` 의 6개이고, 응답 · 입력 record 는 각 인터페이스 안에 둔다. 날짜 파라미터는 포맷 설정을 타지 않게 문자열(`yyyy-MM-dd`, `yyyy-MM`)로 넘긴다.
  - 멤버 이름은 `BoardUserInfoService.fetchUsernames` 를 쓴다(public 으로 바꿈).

## 7. 시험

- API 서비스 단위 시험
  - 잔액 계산(이체 다통화 포함)
  - 내역 검증: type 별 칼럼 조합, 분류 kind 일치, 다른 가계부의 자산·분류 거절, 소수 자릿수
  - 멤버십·역할 검사
  - 초대 수락·만료·재사용 거절
  - 월 범위 계산(시작일 1·25·28, 연말 경계)
- 게이트: 남의 bookId 로 들어오면 403 이 나는지.
- DB 통합은 `BookkeepingDbTest` 로 확인한다. 시스템 속성 `bookkeeping.db.url` 이 있을 때만 돈다(평소 빌드에서는 건너뜀). 버리는 DB 에서만 돌린다.

  ```bash
  docker run -d --name bk-it -e POSTGRES_PASSWORD=x -p 55432:5432 postgres:18.4
  mvn -o -pl bluesky-api/bluesky-api-bookkeeping -am test -Dtest='RulesTest,BookkeepingDbTest' -Dsurefire.failIfNoSpecifiedTests=false -Dbookkeeping.db.url=jdbc:postgresql://localhost:55432/postgres -Dbookkeeping.db.password=x
  docker rm -f bk-it
  ```

## 8. 구현 순서

각 단계는 그 단계만으로 컴파일·시험이 통과하는 지점에서 끝낸다.

1. **스키마**: `schema-create` 를 새로 쓰고 `schema-alter` 에 DROP 과 CREATE 를 넣는다. 사용자가 로컬 DB 에 적용한다.
2. **API 바탕**
   - 옛 domain·constant·converter·repository·service·controller 와 옛 시험을 지운다.
   - 새 record 도메인 6개와 repository 를 만든다.
   - `BookkeepingErrorCode` 와 메시지 파일을 새로 쓴다.
3. **API 서비스와 시험**: 다음 순서로 만든다.
   1. `BookAccess`(멤버십·역할)
   2. Book(만들기 + 기본 데이터·수정·삭제)
   3. Asset·Category(CRUD·숨김·순서)
   4. Entry(검증·CRUD·검색)
   5. 잔액
   6. 월 범위·통계
   7. 초대·멤버
4. **API 컨트롤러**: 5절 경로를 만들고, 모듈 check(spotless·checkstyle)를 돌린다.
5. **게이트 바탕**
   - 옛 bookkeeping 코드를 지운다.
   - 새 HttpExchange 클라이언트·record 와 api-user `findByIdIn` 연결을 만든다.
   - 게이트 test-compile 까지 확인한다.
6. **게이트 화면**: 다음 순서로 만든다.
   1. 목록·만들기·초대 수락. 이때 메뉴를 노출한다.
   2. 월 화면과 입력 모달
   3. 자산
   4. 설정
   5. 통계
7. **마무리**: 게이트 403 시험을 넣고, 로컬에서 띄워 시각 QA(Playwright 로그인 프로필, light/dark, 좁은 폭)를 한다.

## 9. 추가 결정

- **체크카드**(2026-11-03, 2026-12-03 바꿈): 처음에는 kind 를 두지 않고 지출을 은행 자산에 바로 적게 했다. 편한가계부 백업은 체크카드 사용 내역을 카드 자산에 적고, 앱은 그 사용을 연결 계좌 잔액에서 뺀다. 신용카드처럼 두면 마이너스 카드로 보였다.
  - 그래서 `DEBIT_CARD` 를 두고 연결 계좌(`linkedAssetId`)만 잇는다. 잔액은 사용 누적(음수)이고 대금 · 할부가 없다.
  - 은행 잔액(현재 · 월말)은 연결된 체크카드의 내역 증감까지 쌓는다(`AssetService.balanceSources`). 카드 내역을 계좌로 옮기지 않아 카드별 사용은 그대로 보인다. 이 합산이 없으면 계좌가 카드 사용 누적만큼 부풀었다(2026-12-03 사용자 지적, 앱의 계좌 잔액과 맞는다).
  - 자산 화면은 체크카드 잔액 대신 이번 달 사용액과 연결 계좌를 보인다. 자산 총액 · 순자산 · 자산 추이 · 월간 리포트에는 체크카드를 따로 넣지 않는다(gate `AssetKind.inNetWorth`) - 사용은 이미 연결 계좌에서 빠졌다.

## 10. 2차 구현 (2026-11-03)

Q35~Q44 추천대로 만들었다. 스키마는 `schema-alter` 의 "2026-11-03 (2차)" 묶음과 `schema-create` 끝 묶음에 있다.

### 배포 순서 (꼭 이 순서로)

1. 로컬 DB 에 2차 스키마를 적용한다(`schema-alter` 2차 묶음, 다시 돌려도 안전).
2. api-bookkeeping 을 새 코드로 다시 띄운다. 스키마보다 먼저 띄우면 `Entry` 조회가 `installmentMonths` 열이 없어 모두 실패한다.
3. 게이트를 띄운다. 게이트는 새 API 를 못 부르면 예산·즐겨찾기·반복·환율·카드 결제 예정액 자리에 "불러오지 못했습니다" 한 줄만 보이고 나머지 화면은 그대로 뜬다.
   - 옛 API 에 게이트가 할부 개월을 보내면 옛 API 는 그 값을 버린다(일시불로 저장). 그래서 2번을 먼저 한다.

### 기능별

| 기능 | API | 게이트 |
|---|---|---|
| OWNER 이양 | `POST /members/{memberUserId}/owner` - 내 역할을 먼저 MEMBER 로 내리고 대상을 OWNER 로(한 트랜잭션) | 설정 › 멤버: 확인 칸을 골라야 넘어간다 |
| CSV 내보내기 | (없음, 검색 API 를 달마다 나눠 부른다) | `GET /bookkeeping/{id}/export.csv?from&to[&q&categoryId&assetId]` - UTF-8 BOM, 13 열(…·메모·할부), 수식으로 읽힐 글자 앞에 `'`, 최대 10 년. 월 화면 아래 "CSV 내보내기" |
| 예산 | `GET/PUT /budgets` - 전체 1 + 지출 대분류마다 1, 기준통화 자릿수, 0/빈 값 = 지우기 | 월 화면 진행 막대(넘으면 "초과"), 설정 › 월 예산 한 폼(바뀐 칸만 보냄), 통계 표 예산 열(지출 · 대분류 · 기준통화나 환산 보기일 때). 외화 지출은 그 달 환율로 환산해 더하고 없는 통화는 안내 |
| 즐겨찾기 | `GET/POST/DELETE /favorites` - 종류에 맞지 않는 칸은 버림, 값은 비워도 됨 | 새 내역 모달 위 단추(`?fav=` 로 모달을 채움), 모달 "즐겨찾기로 저장"(같은 폼을 `formaction` 으로, 필수 칸 검사 건너뜀), 설정 › 목록 · 지우기 |
| 반복 내역 | `GET/POST/DELETE /recurrings`, `GET /recurrings/due?from&to`(최대 400 일), `POST /recurrings/{id}/confirm?date` | 월 화면 "예정 반복 N건" + 넣기, 모달 "반복으로 저장"(그 날짜로 매월 N일 · 매주 X요일 · 매년 M월 N일), 설정 › 목록 · 지우기 |
| 카드 할부 · 결제 예정액 | `Entry.installmentMonths`(신용카드 지출만 2~36), `GET /assets/card-bills?month` | 지출 모달 할부 선택, 목록 "N개월 할부", 자산 화면 카드 줄 "이번 달 결제 · 다음 달" |
| 기준통화 환산 | `GET/PUT /fx-rates?month` - 외화 1 = 기준통화 rate, NUMERIC(19,8), 기준통화 자신은 거절 | 월 화면에 외화 합계가 있으면 "기준통화 환산" 합계 + "환율 없음: JPY" + 이 달 환율 입력. 통계 화면 통화 선택지 "기준통화 환산"(분류별은 그 달 환율, 12개월 추이는 달마다 그 달 환율, 빠진 통화 · 달은 알림) |
| CSV 가져오기 | `POST /entries/import` - 최대 2000, 전부 아니면 무, `IMPORT_ROW_INVALID` 에 몇 번째와 사유 | `/bookkeeping/{id}/import` 올리기 → 미리보기(줄마다 오류, 오류가 있으면 넣기 막음) → 넣기. 내보내기 형식만, 자산 · 분류는 이름으로 찾고 없으면 오류 |

### 규칙

- **반복**: 자동으로 넣지 않는다. 넣은 회차는 `RecurringDone` 에 남고, 그 내역을 지우면 회차가 다시 보인다. 그 달에 없는 날(31 일 · 2 월 29 일)은 말일로 계산한다. 틀을 지워도 이미 넣은 내역은 남는다.
- **카드 결제 예정액**: 결제 달 M = (M-1 달 일시불 사용액) + (할부 중인 건의 이번 회차 몫). 할부 N 개월이면 산 달 다음 달부터 N 번 낸다. 한 회차 몫은 통화 자릿수에서 내림하고 끝전은 첫 회차에 더한다. 잔액은 산 날 전액이 빠진다.
- **환율**: 통화별 합에 환율을 곱한 뒤 기준통화 자릿수에서 반올림한다. 환율이 없는 통화는 빼고 더한다.
- **가계부 삭제**: 2차 표(Budget · BookFavorite · BookRecurring · RecurringDone · BookFxRate)까지 지운다. 분류를 지우면 그 예산도 지운다.

### 하지 않은 것 (필요해지면)

- 카드사별 이용 기간(전월 15 일 ~ 당월 14 일 등): 달력 월로 계산한다(`CardBills` 의 shortcut 주석).
- 반복 "건너뛰기"(내역 없이 회차 닫기), 반복 · 즐겨찾기 수정과 순서 바꾸기: 지우고 다시 만든다.
- 다른 앱(편한 가계부 등) CSV 형식 읽기, 가져올 때 없는 자산 · 분류 만들기.

### 시험

- API: `RulesTest`(할부 규칙 포함) · `RecurringRulesTest` · `CardBillsTest` · `BookkeepingDbTest`(2차 기능마다 하나, 임시 컨테이너 DB) · `SecondScopeBindingTest`(2차 경로의 JSON · 날짜 · 월 바인딩, 할부가 정식 생성자로 읽히는지) - 53 건.
- 게이트: `BookkeepingCsvExportTest` · `BookkeepingCsvImportTest`(내보낸 파일 왕복) · `BookkeepingBudgetTest` · `BookkeepingFavoriteTest` · `BookkeepingRecurringTest` · `BookkeepingCardTest` · `BookkeepingFxTest` · `BookkeepingStatsFxTest` 와 1차 화면 시험.
- 실제 확인(2026-11-04, 스키마 적용 · API 재기동 뒤): API 스모크 21 항목(실제 로컬 DB) · 가계부 삭제 뒤 2차 표에 남는 행 0, 크롬으로 환율 저장 → 환산 · 예산 반영, 반복 넣기, 즐겨찾기 채우기 · 저장, 카드 할부 저장 · 결제 예정액, 설정 예산 저장, 통계 예산 열 · 환산 보기, CSV 내보내기 → 가져오기 넣기(할부 · 통화 유지).

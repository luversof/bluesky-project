# 편한가계부 백업(.mmbak) 동기화

편한가계부 앱의 백업 파일을 올려 기존 가계부(Book)의 자산 · 분류 · 내역을 갱신한다. 한 번 옮기고 끝나는 이전이 아니라, 편한가계부를 계속 쓰면서 백업을 자주 다시 올리는 동기화다.

## 결정 요약

| 항목 | 결정 |
|---|---|
| 역할 분담 | gate 는 업로드 화면만. 파일 해석과 반영은 bluesky-api-bookkeeping 이 한다. |
| 대상 | 요청 userId 가 OWNER 인 기존 Book. 새 Book 을 만들지 않는다. |
| 반복 실행 | 원본 ID(`externalId`) 기준 upsert. 같은 파일을 다시 올려도 중복되지 않는다. |
| 교체 범위 | 편한가계부에서 온 행(`externalId IS NOT NULL`)만. bluesky 에서 직접 넣은 행은 건드리지 않는다. |
| 트랜잭션 | 파일 하나 = 트랜잭션 하나. 건수 제한 없음(기존 `/entries/import` 의 2000 건 제한과 별개). 한 행이라도 틀리면 전부 롤백. |
| 미리보기 | `dryRun=true` 로 같은 계산을 하고 롤백, 개수와 달라질 내역을 돌려준다. 서버는 파일을 보관하지 않는다. |

## 파일 형식

`.mmbak` 은 SQLite 3 DB 다(iOS Core Data 저장소). 쓰는 테이블:

| 테이블 | 용도 | 주요 칼럼 |
|---|---|---|
| `ZASSETGROUP` | 자산 그룹(사용자 이름) | `ZUID`, `ZASSETGROUPNAME` |
| `ZASSET` | 자산 | `ZUID`, `ZGROUPUID`, `ZNICNAME`, `ZORDER`, `ZISDEL`, `ZCARD_DAYPAY` |
| `ZCATEGORY` | 분류(1 단계) | `ZUID`, `ZDOTYPE`(0 수입 / 1 지출), `ZNAME`, `ZORDER`, `ZISDEL` |
| `ZINOUTCOME` | 내역 | `ZUID`, `ZDO_TYPE`, `ZDATE`, `ZAMOUNT`, `ZASSETUID`, `ZTOASSETUID`, `ZCATEGORYUID`, `ZCONTENT`, `ZMEMO`, `ZISDEL`, `ZTXUIDTRANS` |
| `ZETC` | 앱 설정(키 · 값) | `ZDATAYTYPEKEY`, `ZDATA`, `ZISDEL` - `start_day` 줄만 읽는다(가계부 기준일). 표가 없는 옛 파일도 받는다 |

나머지(문자 매크로 `ZMESSAGEMACRO*`, 즐겨찾기, 태그, 예산, 반복, 사진)는 읽지 않는다. 자산 그룹은 `AssetKind` 로 바꾸는 데만 쓰고 저장하지 않는다.

## 매핑

### 자산

| 편한가계부 그룹(기본 이름) | `AssetKind` |
|---|---|
| 현금 | CASH |
| 은행, 저축 | BANK |
| 체크카드 | DEBIT_CARD, `ZCARDASSETUID` → 연결 계좌 `linkedAssetId`(2026-12-03. 카드 사용 내역은 카드 자산에 두고, 계좌 잔액을 셀 때 뺀다 - 앱과 같다) |
| 카드 | CREDIT_CARD (`ZCARD_DAYPAY` → `paymentDay`) |
| 투자 | INVESTMENT |
| 대출, 마이너스 통장 | LOAN |
| 보험, 선불식카드, 기타, 그 밖의 이름 | ETC |

- `ZNICNAME` → `name`, `ZORDER` 순서 → `displayOrder`, 통화는 KRW.
- `ZISDEL = 0` 은 보이는 자산, `ZISDEL = 3` 은 닫힌 자산(내역이 참조한다) → `hidden = true`. 그 밖의 값은 버린다.
- `openingBalance` = 그 자산의 잔액수정 내역 합(아래 참고).

### 분류

- `ZDOTYPE` 0 → INCOME, 1 → EXPENSE. `parent_id` 는 NULL(원본이 1 단계).
- `ZNAME` → `name`, `ZORDER` 순서 → `displayOrder`.

### 내역

`ZISDEL` 이 0 이거나 NULL 인 행을 쓴다(1 은 지운 행). NULL 은 옛 앱 버전이 쓴 살아 있는 행이다 - 버리면 닫힌 계좌가 0 이 되지 않고 입출금 계좌가 마이너스였다(2026-12-01).

| `ZDO_TYPE` | 처리 |
|---|---|
| 0 | INCOME, 분류 = `ZCATEGORYUID` |
| 1 | EXPENSE, 분류 = `ZCATEGORYUID` |
| 3 | TRANSFER. 보내는 자산 `ZASSETUID`, 받는 자산 `ZTOASSETUID`, `toAmount = amount` |
| 4 | 버린다(같은 이체의 입금 쪽 행. `ZTXUIDTRANS` 로 3 과 짝이다) |
| 7 | 잔액수정(+). 내역으로 넣지 않고 `openingBalance` 에 더한다 |
| 8 | 잔액수정(-). 내역으로 넣지 않고 `openingBalance` 에서 뺀다 |
| 그 밖 | 행 오류 |

- 일시: `ZDATE` 는 2001-01-01T00:00Z 기준 초다. Asia/Seoul 로 바꿔 `entryDate`(DATE) · `entryTime`(TIME) 에 넣는다. 원본의 `ZTXDATESTR` 와 날짜가 같다.
- `ZAMOUNT` → `amount`(원본은 항상 0 이상), `ZCONTENT` → `content`, `ZMEMO` → `memo`.
- 잔액수정을 내역으로 넣지 않는 이유: 시작 잔액이라 수입 · 지출 통계를 왜곡한다.
- 짝 없는 3(입금 행이 지워진 이체)도 `ZTOASSETUID` 가 있으므로 이체로 넣는다.

### 행 오류

다음은 오류로 보고 전체를 롤백한다. 응답에 원본 `ZUID` 와 사유를 담는다.

- 참조하는 자산 · 분류가 파일에 없다.
- 이체의 보내는 자산과 받는 자산이 같다.
- 분류 kind 와 내역 type 이 맞지 않는다.
- 기존 `EntryRules` · `Money` 검증에 걸린다(길이, 자릿수 등).

## 동기화 규칙

모든 원본 행은 `externalId = ZUID` 로 bluesky 행과 짝짓는다. 짝이 있는 행은 원본이 이긴다(매핑한 칼럼을 원본 값으로 덮는다).

가계부 기준일도 원본이 이긴다(2026-12-06): `ZETC` 의 `start_day`(1~28)가 가계부 기준일과 다르면 바꾸고, 결과의 `monthStartDay` 에 전 → 후를 적는다(미리보기도 보여 준다). 없거나 29 이상이면 그대로 둔다.

| 대상 | 원본에 있고 bluesky 에 없음 | 둘 다 있음 | bluesky 에만 있음(`externalId` 있음) |
|---|---|---|---|
| 자산 | 연결 또는 생성 | 바뀐 칼럼만 UPDATE | `hidden = true` |
| 분류 | 연결 또는 생성 | 바뀐 칼럼만 UPDATE | `hidden = true` |
| 내역 | INSERT | 바뀐 칼럼만 UPDATE(id 유지) | DELETE |

- **연결**: 처음 올릴 때 `externalId` 가 없는 기존 행 중 이름이 같은 것(분류는 이름 + kind, 숨긴 것 포함)이 하나뿐이면 그 행에 `externalId` 를 채운다. 없거나 여럿이면 새로 만든다.
- 자산 · 분류는 내역이 참조할 수 있어 지우지 않고 숨긴다.
- 원본 분류에는 숨김이 없다. 화면에서 숨긴 분류는 원본 내역이 쓰지 않으면 숨긴 채 두고, 쓰면 다시 보인다(2026-12-25).
- 화면에서 고친 가져온 행(내역 수정 · 분류 이름 · 분류 합치기)은 다음 동기화가 되돌린다. 동기화한 가계부면 고치는 자리에 그렇게 적는다(`GET /api/books/{bookId}/import/mmbak` 의 `synced`).
- 지워지는 내역은 모두 가져온 내역이다. 반복 회차(`RecurringDone`)는 bluesky 에서 직접 넣은 내역만 가리키므로 따로 정리하지 않는다.
- `externalId IS NULL` 인 행은 읽기(연결 후보)만 하고 바꾸지 않는다.
- 내역 `createdBy` = 요청 userId, `createdDate` = 처음 INSERT 한 시각(UPDATE 때 유지).

## API

`POST /api/books/{bookId}/import/mmbak` (multipart/form-data)

| 파트 / 파라미터 | 설명 |
|---|---|
| `file` | `.mmbak` 파일 |
| `userId` | 요청자. `BookAccess.requireOwner` |
| `dryRun` | `true` 면 계산 후 롤백 |

응답(`MmbakImportResult`):

```json
{
  "dryRun": true,
  "assets":     { "created": 0, "linked": 0, "updated": 0, "hidden": 0, "deleted": 0, "unchanged": 0 },
  "categories": { "created": 0, "linked": 0, "updated": 0, "hidden": 0, "deleted": 0, "unchanged": 0 },
  "entries":    { "created": 0, "linked": 0, "updated": 0, "hidden": 0, "deleted": 0, "unchanged": 0 }
}
```

`changes` 는 달라지는 내역이다(2026-12-24): `[{ "before": 줄, "after": 줄 }]`, 삭제 → 바뀜 → 추가 순이고 추가는 최근 50건, 삭제 · 바뀜은 최근 2,000건까지다. 추가는 `before`, 삭제는 `after` 가 null 이다. 화면은 바뀐 칸만 "전 → 후" 로 적는다.

`sourceLastDate` 는 백업에서 오늘까지 든 마지막 내역의 날이다(2026-12-25). 화면은 이 날이 가계부의 마지막 내역보다 이르면 옛 백업이 아닌지 확인하라고 경고한다.

세 묶음이 같은 모양이다. 자산 · 분류는 `deleted` 가 늘 0(지우지 않고 숨긴다), 내역은 `linked` · `hidden` 이 늘 0 이다. 연결한 행은 `linked` 로만 센다(같이 바뀐 칼럼이 있어도 `updated` 에 더하지 않는다).

- 파일이 SQLite 가 아니거나 필요한 테이블이 없으면 400.
- 행 오류는 400 + `ZUID` · 사유 목록.
- 업로드 파일은 임시 파일로 받아 SQLite 를 읽기 전용(`mode=ro`)으로 열고, 요청이 끝나면 지운다.
- 의존성: `org.xerial:sqlite-jdbc` (api 만).

`GET /api/books/{bookId}/import/mmbak/history?userId=` 는 반영한 동기화를 최근 것부터 10번 준다(2026-12-25). 표는 `MmbakSync` 이고 반영이 끝난 뒤에 쓴다. 표가 없거나 쓰기에 실패해도 동기화는 성공이다.

## gate 화면

- `/bookkeeping/{bookId}/import/mmbak`. 기존 CSV 가져오기 화면 옆에 둔다.
- 위에서 아래로: 파일 입력 → "미리보기"(`dryRun=true`) → 결과 → 결과 끝의 "반영"(`dryRun=false`, 2026-12-24 부터). 둘 다 htmx 로 같은 파일을 보내고 결과 영역만 바꾼다. 파일을 바꾸면 앞 결과를 지운다. 파일 입력이 선택된 채 남으므로 gate 는 파일을 보관하지 않는다. "반영" 은 지워지는 내역이 있을 때만 확인 창(`hx-confirm`)을 거친다.
- 결과는 삭제 · 바뀜을 펼쳐 보이고 추가는 접는다(2026-12-25). 추가 수십 줄이 "반영" 을 몇 화면 아래로 밀었다. 달라질 것이 없으면 "반영" 대신 이미 백업과 같다고 알린다.
- 결과 조각은 오류도 200 으로 낸다(htmx 는 4xx 응답을 바꿔 넣지 않는다). 5xx 는 그대로 던진다.
- gate 는 받은 파일을 HttpExchange 클라이언트(`@RequestPart`)로 api 에 넘긴다.
- 문구는 `bookkeepingUiMessage` 에 둔다. 공통 UI 는 `_components/ui/` 를 쓴다.

## 설정

- gate, api 둘 다 `spring.servlet.multipart.max-file-size` / `max-request-size` 를 20MB 로 올린다(Boot 기본 1MB 로는 실제 백업이 안 올라간다).

## 스키마 변경

`Asset`, `Category`, `Entry` 에 같은 칼럼과 인덱스를 더한다. `schema-create-postgresql-bookkeeping.sql` 과 `schema-alter-postgresql-bookkeeping.sql` 둘 다에 넣는다.

```sql
ALTER TABLE "Entry" ADD COLUMN IF NOT EXISTS "externalId" VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS uk_entry_bookId_externalId
	ON "Entry" ("book_id", "externalId") WHERE "externalId" IS NOT NULL;
-- Asset, Category 도 같은 꼴
```

도메인 레코드(`Asset`, `Category`, `Entry`)에는 `externalId` 를 두지 않는다. 레코드에 두면 기존 수정 경로(`repository.save`)가 값을 모른 채 NULL 로 덮는다. 레코드에 없는 칼럼은 Spring Data JDBC 의 UPDATE 가 건드리지 않으므로, 동기화만 `ExternalIdQuery`(SQL)로 읽고 쓴다. 기존 화면 · API 에는 노출되지 않는다.

## 개인정보

bluesky-project 는 공개 저장소다.

- 실제 백업 파일, 그 안의 자산명 · 금액 · 메모는 저장소(테스트, 픽스처, 주석, 커밋, PR, 이슈)에 넣지 않는다.
- 이 문서의 그룹 이름은 편한가계부의 기본 그룹 이름이다.
- 로그에 내역 내용을 남기지 않는다. 오류에는 `ZUID` 와 사유만 쓴다.

## 테스트

- 테스트용 `.mmbak` 은 테스트 안에서 sqlite-jdbc 로 필요한 테이블만 만들고 지어낸 값으로 채운다. 파일을 커밋하지 않는다.
- 매핑 단위 테스트: 이체 짝(3 넣고 4 버림), 잔액수정 → `openingBalance`, `ZDATE` → Asia/Seoul, `ZISDEL` 걸러내기, 그룹 → `AssetKind`, 행 오류.
- DB 통합 테스트(`BookkeepingDbTest` 방식, `-Dbookkeeping.db.url` 있을 때만): 두 번 올려도 결과가 같다, 원본에서 지운 내역이 지워진다, 직접 넣은 내역은 남는다, `dryRun` 은 아무것도 바꾸지 않는다, 행 오류면 전체 롤백.
- gate: api 를 가짜로 두고 미리보기 · 반영 · 오류 화면.

---
name: verify-book-owner
description: 가계부(bluesky-api-bookkeeping) 멤버 · OWNER 규칙을 TLA+ 모델 검사(TLC)로 확인할 때. "가계부에는 늘 OWNER 가 정확히 한 명" 이 동시에 들어온 요청(OWNER 넘기기 · 나가기 · 추방)의 모든 순서에서 지켜지는지 본다. MemberService · BookAccess · BookMemberRepository · BookMember 스키마(uk_bookMember_owner)를 고쳤을 때, 멤버 기능을 더할 때, "OWNER 없는 가계부" 가 의심될 때.
---

# verify-book-owner

**약속**: 가계부 한 권에는 늘 OWNER 가 정확히 한 명 있다.
**깨지면**: 아무도 초대 · 추방 · OWNER 넘기기 · 가계부 삭제 · 편한가계부 동기화(모두 `requireOwner`)를 못 하는 가계부가 영영 남는다.

테스트는 요청 하나씩만 돈다. 이 검사는 HTTP 요청 최대 3개가 SQL 문장 단위로 섞이는 **모든 순서**를 PostgreSQL READ COMMITTED 규칙대로 다 돌려 본다.

## 파일

`bluesky-parent/bluesky-api/bluesky-api-bookkeeping/verification/book-owner/`

- `BookOwner.tla`: 모델. 단계마다 대응 코드가 주석으로 달려 있다.
- `BookOwner.cfg`: 범위와 검사할 약속(`OwnerExactlyOne`).
- `run.sh`: TLC 를 돌린다. 전체 TLC 출력은 `BookOwner.out`(gitignore)에 남는다.

## 이 변경이 대상인가

아래 코드를 건드렸으면 대상이다. **동기화 커밋은 이 SKILL.md 를 마지막으로 고친 커밋**이다. 모델이 그 커밋의 코드를 그대로 옮겼음을 확인한 뒤에만 이 파일을 고쳐 커밋한다. 동기화 커밋 이후(커밋 안 한 변경 포함) 바뀐 것은 이렇게 본다.

```sh
git diff --stat "$(git log -1 --format=%h -- .claude/skills/verify-book-owner/SKILL.md)" -- \
  bluesky-parent/bluesky-api/bluesky-api-bookkeeping/src/main/java/net/luversof/api/bookkeeping/service/MemberService.java \
  bluesky-parent/bluesky-api/bluesky-api-bookkeeping/src/main/java/net/luversof/api/bookkeeping/service/BookAccess.java \
  bluesky-parent/bluesky-api/bluesky-api-bookkeeping/src/main/java/net/luversof/api/bookkeeping/repository/BookMemberRepository.java \
  bluesky-parent/bluesky-api/bluesky-api-bookkeeping/src/main/java/net/luversof/api/bookkeeping/schema-create-postgresql-bookkeeping.sql
```

| 코드 | 모델 |
| --- | --- |
| `MemberService.transferOwner`: `requireOwner` → 대상 `findByBookIdAndUserId` → `updateRole(나, MEMBER)` → `updateRole(대상, OWNER)` == 0 이면 `NOT_EXIST_MEMBER` | `TransferCheckOwner` → `TransferReadTarget` → `TransferDemote` → `TransferPromote` → `Commit` |
| `MemberService.remove` 본인: `requireMember`, OWNER 면 `OWNER_CANNOT_LEAVE` → `deleteMember` (0 행이고 행이 남았으면 `OWNER_CANNOT_LEAVE`) | `LeaveCheck` → `LeaveDelete` → `Commit` |
| `MemberService.remove` 남: `requireMember` + `requireOwner` → `deleteMember` == 0 이면 `NOT_EXIST_MEMBER` | `KickCheck` → `KickDelete` → `Commit` |
| `BookMemberRepository.updateRole`: `WHERE book_id, user_id` 한 문장 | `WriteRow`: 남이 잠근 행이면 기다리고, 행이 없으면 0 행 |
| `BookMemberRepository.deleteMember`: `WHERE book_id, user_id AND role = 'MEMBER'` 한 문장 | `LeaveDelete` · `KickDelete`: 기다린 뒤 최신 커밋 값이 MEMBER 일 때만 지움 |
| 스키마 `uk_bookMember_owner` (OWNER 행은 가계부당 하나) | `PromoteWaits`(커밋 전 OWNER 변경이 있으면 기다림), `OwnerConflict`(위반이면 롤백) |
| `@Transactional` + PostgreSQL 기본 `read committed` | `View`(커밋된 값 + 자기 쓰기), `Commit`, `Abort` |

모델은 가계부 한 권만 본다. 가계부끼리는 행을 나누지 않으니 한 권으로 충분하다.

## 돌리기

Git Bash 에서(PowerShell 이면 앞에 `bash`):

```sh
sh bluesky-parent/bluesky-api/bluesky-api-bookkeeping/verification/book-owner/run.sh
```

- Java 21 이상과 TLC `tla2tools.jar` v1.7.4 가 필요하다. 기본 위치는 `~/tools/tla/tla2tools-1.7.4.jar` 이고, `TLA2TOOLS` 환경 변수로 바꿀 수 있다. 없으면 스크립트가 받을 주소와 sha256 을 알려 주고 exit 2 로 끝난다. 받기 전에 사용자에게 묻는다.
- 걸리는 시간은 약 5초다. 범위는 사용자 3명, 동시 요청 3개, 요청 수는 무제한이다(슬롯이 끝나면 다음 요청을 받는다).
- 더 깊게 보려면 cfg 의 `Users` 에 `u4` 를 더한다(1분 안팎).
- 결과(위반 경로, 통과 시 상태 그림)는 pstack 의 `/statechart` 스킬로 읽는다. 위반은 가장 짧은 경로를 쉬운 말로 풀어 준다. 통과하면 상태 사이를 어떻게 오가는지 그림으로 보여 준다.

## 결과 읽기

기대하는 결과는 **통과**(`exit 0`, `No error has been found`)다.

- **`OwnerExactlyOne` 위반**: 경로의 각 `State N: <동작>` 을 위 표로 코드 줄에 옮겨 적고, 아래 세 가지를 확인한 뒤 사용자에게 보고한다. 모델이나 약속을 느슨하게 고쳐 통과시키지 않는다.
- **TLC 오류**(`not completely specified`, 파싱 오류, `unexpected exception`): 모델 · cfg 를 고치다 생긴 실수다. 모든 동작이 `committed, pc, req, writes` 를 빠짐없이 정하는지, cfg 주석이 `\*` 로 시작하는지 본다.

### 진짜 결함인가, 모델 실수인가

경로의 단계마다 다음 셋을 확인한다. 셋 다 맞으면 진짜 결함이다.

1. 그 단계가 코드의 SQL 한 문장(또는 커밋)과 맞는다.
2. 그 순서가 READ COMMITTED 에서 실제로 가능하다. SELECT 는 기다리지 않는다. UPDATE · DELETE 는 남이 잠근 행만 기다리고, 풀리면 최신 커밋 값으로 WHERE 를 다시 따져 적용한다.
3. 그 요청을 실제로 보낼 수 있다. 게이트 화면이나 API 로, 그 역할의 사용자가.

하나라도 아니면 모델이 코드와 어긋난 것이다. 모델을 코드에 맞게 고친다.

## 고친 결함 (2026-12-02, 이 검사로 찾음)

다시 생기지 않는지 이 검사가 지킨다. 모델 복사본에서 아래 고침을 되돌리면 각각 8단계 위반 경로로 잡힌다(2026-12-02 확인).

- **F1. 대상이 사라진 뒤의 OWNER 넘기기.** A 가 B 에게 넘기기를 시작해 B 를 읽은 뒤, B 가 나가거나 추방되고 커밋된다. A 는 MEMBER 로 내려가고 `updateRole(B, OWNER)` 는 0 행이었는데, 반환값을 보지 않아 OWNER 0명으로 커밋됐다. 고침: 0 행이면 `NOT_EXIST_MEMBER` 로 롤백한다.
- **F2. `remove` 가 지울 때 역할을 다시 보지 않음.** B 가 자기 역할을 MEMBER 로 읽은 뒤(나가기), 또는 A 가 추방을 시작한 뒤, A→B 넘기기가 커밋된다. 그다음 `delete` 가 이제 OWNER 인 B 를 지웠다. 고침: `deleteMember` 가 `role = 'MEMBER'` 행만 지운다.

## 의도한 변경을 모델에 옮기기

1. 바뀐 메서드의 SQL 문장 순서를 그대로 단계로 옮긴다. 한 단계는 한 문장이다. 두 문장을 한 단계로 합치면 그 사이의 끼어들기를 놓친다.
2. 첫 SELECT 에서 실패하는 요청은 아무것도 바꾸지 않으니 모델에서 뺀다(지금 `*Check` 들이 그렇다). 문장을 실행한 뒤의 실패는 `Abort` 로 옮긴다. 쓴 것이 없는 뒤의 실패는 `Commit` 과 결과가 같다(`LeaveDelete` 주석 참고).
3. 새 멤버 동작(예: OWNER 가 MEMBER 역할 바꾸기)은 같은 모양의 동작을 더하고 `Next` 에 넣는다.
4. 고친 모델이 실제로 실패할 수 있는지 본다. 방금 옮긴 보호 장치 하나를 모델 복사본에서 지우고 돌려 위반하는지 확인한다.
   - 예: `TransferPromote` 의 `View(s, t) = NONE \/` 를 빼면(F1 되돌림) 위반한다.
   - 예: `KickDelete` 의 `# MEMBER` 를 `= NONE` 으로 바꾸면(F2 되돌림) 위반한다.
   - `LeaveCheck` 의 OWNER 검사만 지우는 것은 위반하지 않는다. `deleteMember` 가 OWNER 행을 안 지워서다. 코드도 같다.
5. 통과하면 위 표를 고치고, 이 SKILL.md 를 고친 코드와 같은 커밋(또는 그 뒤 커밋)으로 커밋해 동기화 커밋을 올린다.

## 범위 밖

- 가계부 만들기(`BookService.create`)와 삭제(`BookService.delete`).
- 초대 수락(`MemberService.accept`). MEMBER 만 넣으니 OWNER 수와 상관없다.
- 게이트(bluesky-web-gate)의 화면 흐름. 요청은 API 에 바로 들어온다고 본다.
- 유니크 위반 말고 다른 DB 실패와 연결 끊김. 모두 롤백이라 커밋된 상태를 바꾸지 않는다.
- `remove` 의 `requireMember` + `requireOwner` 는 같은 행을 두 번 읽는다. 모델은 둘째 읽기 하나로 합쳤다. 실제로 가능한 순서는 모두 들어 있고, 첫 읽기에서 실패했을 순서가 더 들어갈 뿐이다.
- 낡은 OWNER 확인으로 MEMBER 를 추방하는 것(넘기기 직후 예전 OWNER 의 추방)은 권한 문제라 이 약속 밖이다. OWNER 수는 바뀌지 않는다.
- 사용자 4명 이상, 동시 요청 4개 이상은 기본 실행에 없다.

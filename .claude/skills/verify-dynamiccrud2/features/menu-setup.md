# 메뉴 등록

관리자가 DB 테이블 하나를 골라 메뉴로 등록하면 조회 화면이 생긴다. 이어서 입력 · 수정 · 삭제 작업을 더하고, 필요 없으면 아래에서부터 지운다.

## Sub-features

- `setup-tree` 프로젝트 → 메인 메뉴를 만든다.
- `setup-menu` 연결과 테이블을 골라 메뉴를 만들면 조회 쿼리가 자동으로 생긴다.
- `setup-query` 기본 쿼리로 입력 작업을 더하면 사용 화면에 단추가 생긴다.
- `setup-delete` 하위가 있으면 지울 수 없고, 비면 확인을 받고 지운다.

## How to get to it (user POV)

- 상단 `관리` → `프로젝트 추가` · `메인 메뉴 추가` · `메뉴 추가`.
- 메뉴 이름을 누르거나, 사용 화면의 `메뉴 관리` 를 누르면 메뉴 관리 화면(작업 추가)이 열린다.

## Driving it with drive.cjs

Preconditions:

- 공통 준비. 주소 이름이 `trial` 인 프로젝트가 없다.

- **프로젝트 · 메인 메뉴 만들기.** 새 프로젝트가 고른 상태로 열리고 제목 옆에 주소가 보인다.

```bash
$D --name setup-tree --path admin --do "click button:프로젝트 추가" --do "fill textbox:프로젝트 이름 = 시험" --do "fill textbox:프로젝트 주소 이름 = trial" --do "click button:추가" --do "click link:시험" --do "expect heading:시험" --do "click button:메인 메뉴 추가" --do "fill textbox:메인 메뉴 이름 = 묶음" --do "fill textbox:메인 메뉴 주소 이름 = group" --do "click button:추가" --do "expect heading:묶음"
```

- **메뉴 만들기.** 연결을 고르면 그 DB 의 테이블 목록이 채워진다. 추가한 뒤 사용 화면을 열면 표본 30건이 나온다.

```bash
$D --name setup-menu --path admin --do "click link:시험" --do "click button:메뉴 추가" --do "fill textbox:메뉴 이름 = 시험 상품" --do "fill textbox:주소 이름 = item" --do "pick connection = verify_sample" --do "pick 테이블 = public.product" --do "shot form" --do "click button:추가" --do "expect link:시험 상품" --do "click link:/item" --do "expect heading:시험 상품" --do "expect columnheader:상품명" --do "absent button:시험 입력"
```

- **입력 작업 더하기.** 편집기가 기본 INSERT 를 채워 준다. 저장하면 사용 화면에 그 이름의 단추가 생긴다.

```bash
$D --name setup-query --path trial/group/item --do "click link:메뉴 관리" --do "click link:입력 추가" --do "fill css:#q-name = 시험 입력" --do "shot editor" --do "click css:dialog[open] button.btn-primary:text-is('저장')" --do "expect link:시험 입력" --do "goto trial/group/item" --do "expect button:시험 입력"
python $V/control.py sql --db dynamiccrud2 --save setup-query "SELECT q.\"kind\", q.\"name\", q.\"queryText\" FROM \"MenuQuery\" q JOIN \"Menu\" m ON m.\"id\" = q.\"menu_id\" WHERE m.\"code\" = 'item' ORDER BY q.\"kind\""
```

- **아래에서부터 지우기.** 메뉴가 있는 동안 메인 메뉴 삭제는 막혀 있다. 확인 창을 받아들이며 메뉴 → 메인 메뉴 → 프로젝트 순서로 지우면 목록에서 사라진다.

```bash
$D --name setup-delete --path admin --do "click link:시험" --do "expect css:button[aria-label='묶음 삭제'][aria-disabled='true']" --do "click button:시험 상품 삭제" --do "absent link:시험 상품" --do "click button:묶음 삭제" --do "absent heading:묶음" --do "click button:시험 삭제 #1" --do "absent link:시험"
python $V/control.py sql --db dynamiccrud2 --save setup-delete "SELECT count(*) AS left_projects FROM \"Project\" WHERE \"code\" = 'trial'"
```

- **Proof.** `setup-query.sql.txt` 에 READ 와 INSERT 두 줄, `setup-delete.sql.txt` 는 0, `setup-delete.json` 의 `dialogs` 에 확인 문구 셋.

## Gotchas

- 이름 · 삭제 아이콘은 줄에 마우스를 올려야 보이지만 접근성 트리에는 늘 있다. 스크린샷에 안 보인다고 없는 것이 아니다.
- 연결 · 테이블 칸은 글자만 쳐서는 제출되지 않는다. 목록에서 골라야 한다(`pick`).
- 같은 테이블을 쓰는 메뉴는 필드 설정을 같이 쓴다. 메뉴를 지워도 필드 설정은 남는다.

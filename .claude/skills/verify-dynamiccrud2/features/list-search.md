# 목록 · 검색

등록된 메뉴를 열면 테이블 행이 쪽 단위로 보인다. 사용자는 검색칸으로 좁히고, 머리글로 정렬하고, 쪽을 넘기고, 한 행을 자세히 본다.

## Sub-features

- `list-search` 부분 일치 · 완전 일치 검색과 초기화, 결과 없음.
- `list-sort` 인덱스가 있는 컬럼 머리글로 오름 · 내림 정렬.
- `list-page` 쪽 넘김이 검색 · 정렬을 유지한다.
- `list-detail` 행 하나의 모든 컬럼을 레이어로 본다.

## How to get to it (user POV)

- `/` 에서 메뉴를 고르거나 왼쪽 메뉴, 또는 주소 `/{프로젝트}/{메인 메뉴}/{메뉴}`.
- 검색 결과 주소를 그대로 공유해 연다(`?f.category=food`).

## Driving it with drive.cjs

Preconditions:

- 공통 준비.

- **검색 · 초기화.** 분류는 완전 일치라 `foo` 로는 0건, `food` 는 그 분류만 나온다. 초기화하면 검색칸이 빈다.

```bash
$D --name list-search --path verify/sample/product --do "fill label:분류 = foo" --do "click button:검색" --do "expect text:조회 결과가 없습니다." --do "fill label:분류 = food" --do "fill label:상품명 = product-0" --do "press Enter" --do "expect text:전체 3건" --do "count css:tbody tr = 3" --do "absent css:tbody td:text-is('book')" --do "shot found" --do "click link:초기화" --do "value label:분류 = "
```

- **정렬 · 쪽 넘김.** 머리글을 한 번 누르면 오름차순(▲), 다시 누르면 내림차순(▼). 둘째 쪽으로 가도 정렬이 이어진다.

```bash
$D --name list-sort-page --path "verify/sample/product?f.name=product-" --do "click css:thead a:text('id')" --do "expect css:thead a:text('▲')" --do "click link:다음 쪽" --do "expect css:tbody tr:first-child td:text-is('product-16')" --do "expect css:[aria-current=page]:text-is('2')" --do "click css:thead a:text('id')" --do "expect css:thead a:text('▼')" --do "absent link:이전 쪽"
```

- **행 자세히.** 목록 줄 끝 아이콘을 누르면 그 행의 모든 컬럼이 세로로 보인다. Esc 로 닫힌다.

```bash
$D --name list-detail --path "verify/sample/product?f.name=product-02" --do "click button:이 행 자세히 보기" --do "expect css:#rowDialog[open] >> text=product-02" --do "expect css:#rowDialog[open] >> text=짝수" --do "shot open" --do "press Escape" --do "count css:#rowDialog[open] = 0"
```

- **메뉴에서 들어오기.** 첫 화면에서 링크만 따라가도 같은 목록에 닿는다.

```bash
$D --name list-entry --path "" --do "click link:상품" --do "expect heading:상품" --do "expect css:tbody tr >> nth=0"
```

- **Proof.** 네 단계의 `.json` 이 모두 `ok: true`, `consoleErrors` 가 비어 있다. `list-search-found.png` 에 검색 조건과 3건이 함께 보인다.

## Gotchas

- 정렬 링크는 인덱스 첫 컬럼(`id` · `분류`)에만 있다. 다른 머리글이 눌리지 않는 것은 정상이다.
- 정렬을 바꾸면 첫 쪽으로 돌아간다.
- 행 작업 · 엑셀 기능을 먼저 돌렸으면 전체 건수는 30이 아니다. 이 파일은 그래서 `product-0` · `product-` 로 좁혀 센다.

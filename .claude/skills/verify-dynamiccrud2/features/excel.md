# 엑셀

메뉴 설정에서 켜면 지금 검색 · 정렬 그대로 목록을 엑셀로 내려받는다. 입력 작업이 있으면 양식을 받아 여러 행을 한꺼번에 넣는다.

## Sub-features

- `excel-enable` 메뉴 설정에서 `엑셀 내려받기` 를 켠다(처음엔 꺼져 있다).
- `excel-download` 검색한 행만 담긴 `.xlsx` 를 받는다.
- `excel-bulk` 채운 양식을 올리면 모든 행이 들어간다.
- `excel-bulk-reject` 틀린 행이 하나라도 있으면 아무것도 넣지 않고 행 번호와 까닭을 보인다.

## How to get to it (user POV)

- 목록 위 `엑셀`(켠 메뉴만), `엑셀로 상품 입력`(입력 작업이 있으면). 켜는 곳은 `메뉴 관리` → 기본 정보.

## Driving it with drive.cjs

Preconditions:

- 공통 준비. 메뉴의 `엑셀 내려받기` 는 꺼져 있다.

- **켜고 내려받기.** 켜기 전에는 단추가 없다. 켠 뒤 `toy` 를 검색해 받는다.

```bash
$D --name excel-enable --path verify/sample/product --do "absent link:엑셀" --do "click link:메뉴 관리" --do "check checkbox:엑셀 내려받기" --do "click button:저장 #1" --do "expect css:input[name=enableExcel]:checked"
$D --name excel-download --path "verify/sample/product?f.name=product-0&f.category=toy" --do "expect text:전체 3건" --do "download link:엑셀"
```

- **여러 행 넣기.** 첫 줄은 양식의 칸 이름이다. 올리면 두 행이 목록에 보인다.

```bash
python $V/control.py xlsx excel-bulk-input.xlsx '["상품명","분류","price","on_sale","released_at","비고"]' '["bulk-a","book",1,"true","2026-11-26 10:00:00","하나"]' '["bulk-b","food",2.5,"false",null,null]'
$D --name excel-bulk --path "verify/sample/product?f.name=bulk-" --do "click button:엑셀로 상품 입력" --do "download link:양식 내려받기" --do "upload css:#bulk-file = excel-bulk-input.xlsx" --do "click button:검사하고 넣기" --do "expect cell:bulk-a" --do "expect cell:bulk-b"
python $V/control.py sql --save excel-bulk "SELECT name, category, price, on_sale, released_at, \"비고\" FROM product WHERE name LIKE 'bulk-%' ORDER BY name"
```

- **틀린 행 거부.** 둘째 행의 숫자가 글자다. 맞는 첫 행까지 하나도 들어가지 않는다.

```bash
python $V/control.py xlsx excel-bulk-reject-input.xlsx '["상품명","분류","price","on_sale","released_at","비고"]' '["bad-a","book",1,"true",null,null]' '["bad-b","food","많이","true",null,null]'
$D --name excel-bulk-reject --path "verify/sample/product?f.name=bad-" --do "click button:엑셀로 상품 입력" --do "upload css:#bulk-file = excel-bulk-reject-input.xlsx" --do "click button:검사하고 넣기" --do "expect text:틀린 행이 1개 있어 아무것도 넣지 않았습니다." --do "expect css:dialog[open] li:has-text('3행')"
python $V/control.py sql --save excel-bulk-reject "SELECT count(*) AS inserted FROM product WHERE name LIKE 'bad-%'"
```

- **Proof.** `excel-download-*.xlsx` 를 열어 머리글과 `toy` 3행을 센다. `excel-bulk.sql.txt` 두 행, `excel-bulk-reject.sql.txt` 는 0.

## Gotchas

- 행 번호는 엑셀 줄 번호다(머리글이 1행).
- 저장 단추는 값이 바뀌어야 켜진다.

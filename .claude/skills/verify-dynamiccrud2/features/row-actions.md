# 행 작업(입력 · 수정 · 삭제)

목록 위 단추로 새 행을 넣고, 줄 끝 단추로 그 행을 고치고, 체크한 행을 한꺼번에 지운다. 폼은 목록 위 레이어로 뜬다.

## Sub-features

- `row-insert` 폼으로 한 행을 넣는다. 필수 칸이 비면 보내지 않는다.
- `row-update` 폼이 그 행 값으로 채워지고, 고치지 않은 컬럼은 그대로다(마이크로초까지).
- `row-delete` 체크한 여러 행을 지운다.
- `row-reject` DB 가 거부하면 폼에 까닭이 뜨고 아무것도 바뀌지 않는다.

## How to get to it (user POV)

- 목록 위 `상품 입력` · `선택 상품 삭제`, 줄 끝 `상품 수정`. 이름은 작업 이름을 따른다.

## Driving it with drive.cjs

Preconditions:

- 공통 준비. `product-01` 의 `released_at` 은 `2026-01-02 09:00:00.123456` 이다.

- **입력.** 필수 칸을 비우고 실행하면 레이어가 그대로 있다. 채우고 실행하면 목록이 다시 열리고 새 행이 보인다.

```bash
$D --name row-insert --path "verify/sample/product?f.name=new-item" --do "click button:상품 입력" --do "click button:실행" --do "expect css:dialog[open]" --do "fill label:상품명 * = new-item" --do "fill label:분류 * = toy" --do "fill label:price * = 12.5" --do "select label:on_sale = true" --do "fill label:비고 = 한글 메모" --do "shot form" --do "click button:실행" --do "expect cell:new-item" --do "count css:dialog[open] = 0"
python $V/control.py sql --save row-insert "SELECT name, category, price, on_sale, released_at, \"비고\" FROM product WHERE name = 'new-item'"
```

- **수정.** 이름만 고친다. 초 아래 자릿수가 있는 일시는 글자칸으로 보이고, 저장한 뒤에도 그대로다.

```bash
$D --name row-update --path "verify/sample/product?f.name=product-01" --do "click button:상품 수정" --do "value label:released_at = 2026-01-02T09:00:00.123456" --do "fill label:상품명 * = product-01-renamed" --do "shot form" --do "click button:실행" --do "expect cell:product-01-renamed"
python $V/control.py sql --save row-update "SELECT * FROM product WHERE id = 1"
```

- **거부.** 폼 검사는 지나지만 DB 가 받지 않는 값(`price` 는 `NUMERIC(10,2)` 라 자릿수 초과)을 넣으면 폼에 까닭이 뜨고 행은 그대로다.

```bash
$D --name row-reject --path "verify/sample/product?f.name=product-03" --do "click button:상품 수정" --do "fill label:price * = 99999999999" --do "click button:실행" --do "expect css:dialog[open] [role=alert]:has-text('실행 실패')"
python $V/control.py sql --save row-reject "SELECT id, price FROM product WHERE id = 3"
```

- **선택 삭제.** 두 행을 체크하고 실행하면 둘 다 사라진다. 체크하지 않은 행은 남는다.

```bash
$D --name row-delete --path "verify/sample/product?f.name=product-2" --do "check css:tr:has(td:text-is('product-28')) input[name=rows]" --do "check css:tr:has(td:text-is('product-29')) input[name=rows]" --do "click button:선택 상품 삭제" --do "expect text:선택한 행 2개" --do "shot form" --do "click button:실행" --do "absent cell:product-28" --do "absent cell:product-29" --do "expect cell:product-27"
python $V/control.py sql --save row-delete "SELECT id, name FROM product WHERE id BETWEEN 27 AND 30 ORDER BY id"
```

- **Proof.** `row-insert.sql.txt` 에 넣은 값 한 행, `row-update.sql.txt` 에 새 이름과 `.123456`, `row-reject.sql.txt` 는 `300.00`, `row-delete.sql.txt` 에 27 · 30 만.

## Gotchas

- 폼은 htmx 로 뜬다. 고정 시간을 기다리지 말고 `expect` 로 기다린다.
- 성공하면 보던 목록 주소를 그대로 다시 연다. 이름을 바꿔 검색 조건에서 벗어나면 목록에서 사라지는 것이 정상이다.
- 한 행 키에 두 행이 맞으면 거부하는 규칙은 PK 가 있는 `product` 로는 만들 수 없다. 어댑터 테스트가 본다.

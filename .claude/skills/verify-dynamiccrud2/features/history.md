# 변경 이력 · 되돌리기

화면에서 한 입력 · 수정 · 삭제가 누가 · 언제 · 어떤 값으로 했는지 남는다. 관리자는 수정과 삭제를 한 건씩 되돌린다.

## Sub-features

- `history-list` 데이터 변경 탭에 바뀐 컬럼이 전 → 후로 보인다.
- `history-revert-update` 수정을 되돌리면 옛 값으로 돌아간다.
- `history-revert-delete` 삭제를 되돌리면 같은 행이 다시 생긴다.
- `history-revert-stale` 그 사이 행이 또 바뀌었으면 되돌리지 않는다.

## How to get to it (user POV)

- 사용 화면 `메뉴 관리` → `변경 이력` → `상품 데이터 변경` 처럼 끝이 `데이터 변경` 인 탭.

## Driving it with drive.cjs

Preconditions:

- 공통 준비. `product-10` · `product-11` · `product-12` 를 아직 건드리지 않았다.

- **수정하고 되돌리기.** 이력에 `product-10` → `product-10x` 가 보인다. 되돌리면 옛 이름으로 돌아가고 그 줄은 `되돌림` 이 된다.

```bash
$D --name history-revert-update --path "verify/sample/product?f.name=product-10" --do "click button:상품 수정" --do "fill label:상품명 * = product-10x" --do "click button:실행" --do "expect cell:product-10x" --do "click link:메뉴 관리" --do "click link:변경 이력" --do "click css:a:text('데이터 변경')" --do "expect css:tr:has(ins:text('product-10x')) del:text('product-10')" --do "shot changed" --do "click css:tr:has(ins:text('product-10x')) button:text-is('되돌리기')" --do "expect css:tr:has(ins:text('product-10x')) >> text=되돌림"
python $V/control.py sql --save history-revert-update "SELECT * FROM product WHERE id = 10"
```

- **삭제하고 되돌리기.** 지운 행이 같은 id 와 값으로 다시 생긴다.

```bash
$D --name history-revert-delete --path "verify/sample/product?f.name=product-11" --do "check checkbox:행 선택" --do "click button:선택 상품 삭제" --do "click button:실행" --do "expect text:조회 결과가 없습니다." --do "click link:메뉴 관리" --do "click link:변경 이력" --do "click css:a:text('데이터 변경')" --do "click css:tr:has(del:text('product-11')) button:text-is('되돌리기')" --do "expect css:tr:has(del:text('product-11')) >> text=되돌림" --do "goto verify/sample/product?f.name=product-11" --do "expect cell:product-11"
python $V/control.py sql --save history-revert-delete "SELECT * FROM product WHERE id = 11"
```

- **그 사이 바뀐 행.** 화면에서 고친 뒤 다른 곳에서 같은 행이 또 바뀌면(SQL 로 흉내) 되돌리기를 거부하고 지금 값을 지킨다.

```bash
$D --name history-stale-edit --path "verify/sample/product?f.name=product-12" --do "click button:상품 수정" --do "fill label:상품명 * = product-12x" --do "click button:실행" --do "expect cell:product-12x"
python $V/control.py sql "UPDATE product SET name = 'product-12-other' WHERE id = 12"
$D --name history-revert-stale --path verify/sample/product --do "click link:메뉴 관리" --do "click link:변경 이력" --do "click css:a:text('데이터 변경')" --do "click css:tr:has(ins:text('product-12x')) button:text-is('되돌리기')" --do "expect css:main [role=alert]:has-text('되돌리지 않았습니다')"
python $V/control.py sql --save history-revert-stale "SELECT id, name FROM product WHERE id = 12"
```

- **Proof.** SQL 파일이 차례로 `product-10`, 원래 값의 11번 행, `product-12-other`. 되돌리기 단계의 `dialogs` 에 확인 문구.

## Gotchas

- 이 이력은 화면(과 JSON API)으로 한 것만 남는다. SQL 로 직접 바꾼 것은 없다.
- 메뉴 관리에서 `변경 이력` 을 누르면 설정 변경 탭이 먼저 열린다. 행 변경은 옆 탭이다.

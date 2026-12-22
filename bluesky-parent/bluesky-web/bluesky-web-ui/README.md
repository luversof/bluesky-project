# bluesky-web-ui

bluesky 웹 화면(jte + Tailwind v4)이 함께 쓰는 CSS. daisyUI 를 쓰지 않고 같은 이름(`.btn` · `.card` · `.input` · `.badge` …)으로 다시 만든 것을 여기 모았다. Maven 모듈이 아니다 - 각 앱의 Tailwind 빌드가 상대 경로로 가져가고, 빌드한 `static/main.css` 를 앱마다 커밋한다(Jenkins 는 프런트엔드를 빌드하지 않는다).

| 파일 | 내용 |
|---|---|
| `tokens.css` | 디자인 토큰: 색(light · dark), 둥글기(`--radius-box` 8px · `--radius-field` 4px), 그림자, 표면선 · 입력칸 경계선 |
| `components.css` | 아래 컴포넌트 전부를 gate 에 있던 순서대로 가져온다 |
| `components/button.css` | `.btn` (크기 · 색 · ghost · outline). 기본 단추는 입력칸과 같은 흰 바탕 + 경계선(`--color-control-line`), 색 단추는 경계선 없음. 테두리형 빨강은 `.btn-error-outline`, 처리 중은 `aria-busy="true"`(도는 고리). 색 단추를 더하면 `:hover` 바탕도 같이 준다(`SharedTokensTest` 가 막는다) |
| `components/card.css` | `.card` · `.card-body` · `.card-title` · `.card-actions`. 구역 제목(15px · 굵게 · 앞 막대)은 카드의 `h2.card-title`, 카드 밖은 `.section-title` - 크기 · 굵기 클래스를 붙이지 않는다. 태그 · 속성을 그대로 둬야 하는 상자(form · nav · details · data-*)는 같은 표면 `.surface`, 그림자 없는 안쪽 판은 `.surface-inset`. 바탕 · 엷은 선 · 그림자는 `.card` 하나로 - 마크업에 `bg-base-100` · `border` · `shadow-sm` 을 붙이지 않는다(`SharedTokensTest` 가 막는다). 안쪽 여백은 `.card-body`(24px) 또는 `p-4` |
| `components/badge.css` | `.badge` (크기 · 색). 의미색(-primary · -info · -success · -warning · -error)은 옅은 바탕 + 색 글자라 `-outline` 이 없어도 같다. 꽉 찬 바탕은 `-neutral` 하나, `-ghost` 는 맨 `.badge` 와 같은 모양의 옛 이름, `-secondary` 는 없다 |
| `components/table.css` | `.table` (-sm · -xs · -zebra · -pin-rows, 줄 hover). 머리 칸 바탕 `--table-head-bg` 는 불투명 - 앱의 붙는(sticky) 칸이 같은 값을 쓴다 |
| `components/label.css` | `.label`(줄 감싸개) · `.label-text`(글자) · `.form-control`. 칸 이름 글자는 `.label-text` |
| `components/input.css` | `.input` · `.textarea` · `.select` (-sm · -xs) + 컨트롤 경계선 색 |
| `components/checkbox.css` | `.checkbox` · `.toggle` (브라우저 기본 대신 직접 그린 상자) |
| `components/alert.css` | `.alert` (info · success · warning · error) · `.alert-icon`. 색 글자 · 같은 색 테두리 · 8% 바탕, 글자 대비 4.5:1 이상 |
| `components/misc.css` | loading · stats · join · tabs · menu · navbar · dock · dropdown · tooltip · collapse · divider · link · toast · footer · skeleton · 색 변형. `.join` 은 hidden input 을 빼고 처음 · 끝 칸을 고른다. `.link` 는 강조색 · 중간 굵기(dynamiccrud2 모양), 탭은 `.tabs.tabs-box > .tab`(지금 탭: `tab-active` · `aria-selected` · `aria-current="page"`) |
| `components/icon-help.css` | `.icon-btn`(24px 아이콘 단추, `data-tip` 설명 말풍선, `aria-disabled`) · `.help` · `.help-btn` · `.help-tip`(물음표 도움말). 공용 부품 themeToggle · allToggle · help 의 모양 - 앱 main.css 는 자리 맞춤만 덧붙인다(`SharedUiCopyTest` 가 막는다) |

## 쓰는 법

앱의 `src/main/frontend/main.css` 맨 위. 전부 쓰면(gate):

```css
@import "tailwindcss";
@import "../../../../bluesky-web-ui/tokens.css";
@import "../../../../bluesky-web-ui/components.css";
```

두 앱 모두 전부 가져온다(2026-12-04 사용자: 전부 공통으로). 파일을 골라 가져오는 것도 되지만, 앱마다 모양이 갈라지므로 하지 않는다.

- 앱 자신의 `@layer components` 규칙은 공통 뒤에 온다. 같은 우선순위면 앱이 이긴다.
- 앱 전용 토큰(gate 의 본문 폰트, PoE 인게임 · 인쇄 팔레트)과 화면 전용 클래스(지표 카드 · 달력 칸 등)는 앱 `main.css` 에 둔다.
- 공통 토큰 · 컴포넌트를 앱에서 다시 정의하지 않는다 - gate 의 `SharedTokensTest` 가 막는다(dynamiccrud2 는 공통 파일의 클래스 전부를 본다). 앱에만 있는 것(dynamiccrud2 의 모달 · 고른 검색칸 · 상단 앱 이동 등)은 앱 `main.css` 에 둔다.
- `components.css` 의 순서는 gate 에 있던 순서 그대로다. 바꾸면 같은 우선순위 규칙의 승부가 바뀔 수 있다.

## 고친 뒤

견본 화면: gate 의 `/dev/components`(예: https://gate.web.bluesky.local/dev/components) 가 파일마다 클래스를 한 벌씩 그린다. 라이트 · 다크를 함께 본다.

쓰는 앱 모두 다시 빌드해 `static/main.css` 를 함께 커밋한다.

- gate: `src/main/frontend` 에서 `npm run build:css` 와 `npm run build:manifest`. 지문(`frontend-build.json`)에 `tokens.css` · `components.css` · `components/*` 가 들어 있어, 빌드를 빼먹으면 `FrontendAssetFreshnessTest` 가 깨진다.
- dynamiccrud2: `src/main/frontend` 에서 `npm run build`.

gate 의 CSS 원본 검사 테스트는 `GateCss.source()`(토큰 + 컴포넌트 + main.css 를 가져오는 순서대로 이은 글자)를 읽는다. 대비 기준(입력칸 경계 3:1, 글자 4.5:1)도 여기서 잰다.

## 화면 부품(jte) · 공통 동작(js)

`jte/_components/*.jte`(카드 · 도움말 · 안내 · combobox · 추가형 목록 · 테마 단추 · 모두 펼치기 · 접기 등)와 `js/ui.js`(그 부품들이 다는 `data-*` 표식에 반응하는 동작)의 원본도 여기다. 쓰는 앱은 복사본을 갖는다 - jte 는 앱 안에서 컴파일되고 Maven 모듈 의존을 만들지 않기 위해서다.

- 원본 jte 는 dynamiccrud2 모양이다: 문구는 `Msg.t("키")`, 키와 값은 `jte/ui-messages.properties` · `ui-messages_en.properties`.
- dynamiccrud2 는 그대로 복사한다. 앱의 `messages*.properties` 에 같은 키 · 값이 있어야 한다.
- bluesky-cloud 의 config-admin 은 `Msg.t` 를 한국어 글자로 바꿔 복사한다(다국어 없음).
- gate 는 jte 부품을 목록(`SharedUiCopyTest.COMPONENTS`, 지금은 `alert` · `btnIcon` · `card` · `emptyState` · `help` · `helpIcon` · `pageHeader`)으로 골라 복사한다. 문구 함수 `Msg.t` 는 gate 의 `net.luversof.web.gate.util.Msg`(gate 메시지 `uiMessage`)로 바꿔 복사하니, 원본에 새 문구 키를 더하면 gate `uiMessage` 에도 더한다. gate 자신의 부품(`_components/ui/`)과 겹치는 것은 하나로 합칠 때 목록에 더한다. `ui.js` 는 쓰지 않는다(gate 는 TS 묶음).
- 안내 상자는 세 앱 모두 `_components/alert` 로만 그린다(`message` 한 줄, `content` 여러 줄 · 링크, `action` 오른쪽 단추, `hidden` + `[data-alert-text]` 는 스크립트가 채우는 상자, `hook` 은 `data-alert` 표식). 화면 · 스크립트가 `class="alert …"` 를 손으로 만들면 각 앱의 `SharedUiCopyTest` 가 실패한다.
- 순서 바꾸기는 `_components/dragHandle`(⠿ 손잡이, `.drag-handle` 은 `components/icon-help.css`) + `js/reorder.js` 다. `[data-reorder-url]` 목록 바로 아래 `[data-id]` 항목을 끌거나 화살표 키로 옮긴다. 주소가 있으면 `ids=…` 로 바로 보내고, 비어 있으면 목록에 `reorder` 이벤트만 낸다(폼이 저장 때 화면 순서로 보내거나, 화면 스크립트가 받아 저장). 가로 목록(flex 줄)은 좌우로 재고 ← → 도 받는다. dynamiccrud2 · config-admin 이 복사해 쓴다.
- `js/ui.js` 는 그대로 복사한다. 앱 전용 동작은 앱의 다른 파일(dynamiccrud2 는 `js/dc2.js`)에 둔다. 테마 저장 키는 `<html data-theme-key>`.

복사본은 앱에서 고치지 않는다. 원본을 고친 뒤 각 앱에서 다시 만든다:

```
mvn test -Dtest=SharedUiCopyTest -Dui.sync=true
```

앱의 `SharedUiCopyTest` 는 복사본이 원본과 다르면 실패한다. config-admin 의 것은 bluesky-project 가 옆 폴더(`../bluesky-project`)에 없으면(Jenkins) 건너뛴다.

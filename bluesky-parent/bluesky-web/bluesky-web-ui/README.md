# bluesky-web-ui

bluesky 웹 화면(jte + Tailwind v4)이 함께 쓰는 CSS. daisyUI 를 쓰지 않고 같은 이름(`.btn` · `.card` · `.input` · `.badge` …)으로 다시 만든 것을 여기 모았다. Maven 모듈이 아니다 - 각 앱의 Tailwind 빌드가 상대 경로로 가져가고, 빌드한 `static/main.css` 를 앱마다 커밋한다(Jenkins 는 프런트엔드를 빌드하지 않는다).

| 파일 | 내용 |
|---|---|
| `tokens.css` | 디자인 토큰: 색(light · dark), 둥글기(`--radius-box` 8px · `--radius-field` 4px), 그림자, 표면선 · 입력칸 경계선 |
| `components.css` | 아래 컴포넌트 전부를 gate 에 있던 순서대로 가져온다 |
| `components/button.css` | `.btn` (크기 · 색 · ghost · outline). 기본 단추는 입력칸과 같은 흰 바탕 + 경계선(`--color-control-line`), 색 단추는 경계선 없음 |
| `components/card.css` | `.card` · `.card-body` · `.card-title` · `.card-actions`. 바탕 · 엷은 선 · 그림자는 `.card` 하나로 - 마크업에 `bg-base-100` · `border` · `shadow-sm` 을 붙이지 않는다(`SharedTokensTest` 가 막는다). 안쪽 여백은 `.card-body`(24px) 또는 `p-4` |
| `components/badge.css` | `.badge` (크기 · 색 · outline) |
| `components/table.css` | `.table` (-sm · -xs · -zebra · -pin-rows, 줄 hover). 머리 칸 바탕 `--table-head-bg` 는 불투명 - 앱의 붙는(sticky) 칸이 같은 값을 쓴다 |
| `components/label.css` | `.label` · `.label-text` · `.form-control` |
| `components/input.css` | `.input` · `.textarea` · `.select` (-sm · -xs) + 컨트롤 경계선 색 |
| `components/checkbox.css` | `.checkbox` · `.toggle` |
| `components/alert.css` | `.alert` (info · success · warning · error) · `.alert-icon`. 색 글자 · 같은 색 테두리 · 8% 바탕, 글자 대비 4.5:1 이상 |
| `components/misc.css` | loading · stats · join · tabs · menu · navbar · dock · dropdown · tooltip · collapse · divider · link · toast · footer · skeleton · 색 변형. `.join` 은 hidden input 을 빼고 처음 · 끝 칸을 고른다 |

## 쓰는 법

앱의 `src/main/frontend/main.css` 맨 위. 전부 쓰면(gate):

```css
@import "tailwindcss";
@import "../../../../bluesky-web-ui/tokens.css";
@import "../../../../bluesky-web-ui/components.css";
```

일부만 쓰면 daisyUI 의 include 처럼 파일을 고른다(dynamiccrud2 는 단추 · 카드 · 배지 · 표 · 입력칸 · 알림):

```css
@import "../../../../bluesky-web-ui/tokens.css";
@import "../../../../bluesky-web-ui/components/button.css";
@import "../../../../bluesky-web-ui/components/card.css";
@import "../../../../bluesky-web-ui/components/badge.css";
@import "../../../../bluesky-web-ui/components/table.css";
@import "../../../../bluesky-web-ui/components/input.css";
@import "../../../../bluesky-web-ui/components/alert.css";
```

- 앱 자신의 `@layer components` 규칙은 공통 뒤에 온다. 같은 우선순위면 앱이 이긴다.
- 앱 전용 토큰(gate 의 본문 폰트, PoE 인게임 · 인쇄 팔레트)과 화면 전용 클래스(지표 카드 · 달력 칸 등)는 앱 `main.css` 에 둔다.
- 공통 토큰 · 가져온 컴포넌트를 앱에서 다시 정의하지 않는다 - gate 의 `SharedTokensTest` 가 막는다. 가져오지 않은 컴포넌트는 앱이 자기 것을 둔다.
- `components.css` 의 순서는 gate 에 있던 순서 그대로다. 바꾸면 같은 우선순위 규칙의 승부가 바뀔 수 있다.

## 고친 뒤

견본 화면: gate 의 `/dev/components`(예: https://gate.web.bluesky.local/dev/components) 가 파일마다 클래스를 한 벌씩 그린다. 라이트 · 다크를 함께 본다.

쓰는 앱 모두 다시 빌드해 `static/main.css` 를 함께 커밋한다.

- gate: `src/main/frontend` 에서 `npm run build:css` 와 `npm run build:manifest`. 지문(`frontend-build.json`)에 `tokens.css` · `components.css` · `components/*` 가 들어 있어, 빌드를 빼먹으면 `FrontendAssetFreshnessTest` 가 깨진다.
- dynamiccrud2: `src/main/frontend` 에서 `npm run build`.

gate 의 CSS 원본 검사 테스트는 `GateCss.source()`(토큰 + 컴포넌트 + main.css 를 가져오는 순서대로 이은 글자)를 읽는다. 대비 기준(입력칸 경계 3:1, 글자 4.5:1)도 여기서 잰다.

## 아직 앱마다 다른 것

dynamiccrud2 는 라벨 · 링크 · 체크박스를 자기 것으로 쓴다. 모양이 gate 와 다르다:

- 라벨은 블록 · 작은 굵은 글자
- 링크는 밑줄 없는 기본색
- 체크박스는 브라우저 기본(accent-color)

하나로 맞추려면 어느 쪽 모양으로 할지 정한 뒤 dynamiccrud2 가 그 파일을 가져오게 한다.

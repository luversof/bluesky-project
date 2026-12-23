---
name: verify-gate
description: bluesky-web-gate(주식 화면 - 대시보드 · 자산 성장 · 자산 현황 · 배당 · 매매 · 시뮬레이터 · 지수 비교 · 종목 상세, https://dev.bluesky.local)를 공용 게이트(40122)와 따로 검증 전용 포트(기본 40199)로 띄우고, 로그인된 Playwright 프로필로 사용자가 여는 화면 그대로 열어 스크린샷 · 화면 글자 · 계산된 CSS/차트 값으로 변경이 동작함을 증명할 때. "게이트 화면 확인", "차트 바뀐 거 봐줘", 주식 화면 JTE · TS · CSS · 컨트롤러를 고친 뒤 커밋 전 증거가 필요할 때.
---

# verify-gate

게이트를 **검증 전용 포트(기본 40199)** 로 하나 더 띄워 주식 화면을 열고, 증거를 남긴 뒤 내린다. 공용 게이트 `40122`(사용자 · PoE 세션이 같이 쓴다)는 띄우지도 몰지도 내리지도 않는다 - 도우미가 거부한다.

- 데이터는 **진짜다**: 로컬 api-stock 의 사용자 DB 를 읽는다. 시드가 없으니 증명은 금액이 아니라 **화면 구조 · 고정 문구 · 계산된 스타일 · 차트 설정 · 내가 만든 상태 변화**로 한다.
- **쓰기 금지**: 매매 · 배당 입력, 관리 화면의 시세 수집 · 데이터 갱신 단추는 실제 DB 를 바꾸고 KIS 를 부른다. 사용자가 시키지 않으면 누르지 않는다.
- 브라우저 프로필(`~/.verify-gate/profile`)은 사용자 Chrome 과 따로다. 화면이 localStorage 에 남기는 설정(기간 · 테마 · 차트 눈금 · 펼침)이 사용자 브라우저로 새지 않는다.
- 로그인 쿠키는 포트를 가리지 않는다(`dev.bluesky.local`) - 한 번 로그인하면 40122 · 40199 어디서나 통한다.

도우미 두 개(이 폴더). 명령은 Git Bash 기준이고 PowerShell 도 같다.

```bash
V=bluesky-project/.claude/skills/verify-gate      # 워크스페이스 루트(git-bluesky) 기준
python $V/control.py launch|doctor|stop [--port 40199]
node   $V/drive.cjs  login|open ...
```

## Launch

```bash
python $V/control.py launch --run <이름>            # 포트 40199, 증거 ~/.verify-gate/evidence/<이름>/
python $V/control.py launch --run <이름> --build-frontend   # TS · main.css 를 고쳤으면(npm run build 먼저)
python $V/control.py launch --run <이름> --stock-api http://localhost:30134   # 40134 를 안 띄웠으면 이 PC 클러스터의 api-stock
```

- 하는 일: 모듈 루트(`bluesky-parent/bluesky-web/bluesky-web-gate`)에서 `mvn -o spring-boot:run -Dspring-boot.run.profiles=localdev` 를 SSL 키스토어(`~/.verify-gate/keystore.json` 의 `{"path": "<PKCS12 파일>", "password": "..."}`, 저장소에는 넣지 않는다) · `-Dserver.port=<port>` · `-Deureka.client.register-with-eureka=false` 로 띄운다(두 번째 게이트가 같은 이름으로 eureka 에 서지 않게).
- 준비 = 로그에 `Started Application` + `GET /` 가 200/302. 보통 35~45초, 300초까지 기다린다. 성공하면 `ready https://dev.bluesky.local:40199/ · app pid … · run … · evidence …` 한 줄.
- 템플릿(JTE)은 localdev 에서 `src/main/jte` 를 바로 읽어 **재기동 없이** 반영된다. Java · properties · 정적 파일(빌드한 JS/CSS)은 launch 때의 것이다 - 고쳤으면 stop · launch.
- 쓰려는 포트에 이미 무언가 있으면 건드리지 않고 멈춘다. 40122 로는 띄우지 않는다.
- `~/.m2` 의 SNAPSHOT 이 어긋나 있으면(아래 Gotchas) `--mvn-extra "-Dmaven.repo.local=<head> -Dmaven.repo.local.tail=C:\Users\<you>\.m2\repository"` 또는 환경변수 `VERIFY_GATE_MVN_EXTRA` 로 별도 저장소를 쓴다.
- 의존: config server(원격), user 서비스(로그인 세션, 원격), **api-stock - 기본 `https://dev.bluesky.local:40134`(로컬, 따로 띄움), `--stock-api <주소>` 로 바꾼다**. 클러스터의 것(`http://localhost:30134`)은 배포된 판이라 api-stock 을 고친 것은 거기서 안 보인다. PoE 화면은 api-poe(40135)가 필요하다.

## Doctor

```bash
python $V/control.py doctor            # 이상하면 언제든 먼저
```

`doctor ok` 가 아니면 몰기 전에 고친다. 보는 것: 이 도우미가 띄운 인스턴스인지(상태 파일 · 포트 주인 pid) · `GET /` 200/302 · 로그의 `IncompatibleClassChangeError`(어긋난 jar) · `stock view failed`(api-stock 연결 실패) · launch 가 고른 api-stock 의 `/actuator/health` 200 · **띄운 뒤 바뀐 Java/resources/pom**(있으면 옛 코드로 도는 중) · 빌드 안 한 TS.
로그인은 doctor 가 못 본다 - `drive.cjs` 가 종료 코드 3 으로 알린다.

## Login (한 번, 만료되면 다시)

```bash
node $V/drive.cjs login --port 40199
```

머리 있는 Chrome 창이 뜬다. **사용자가** 그 창에서 GitHub 로 로그인한다(비밀번호 · 2단계 인증은 에이전트가 넣지 않는다). `/stock` 이 로그인으로 튕기지 않으면 창이 저절로 닫힌다(10분 대기). 로그인 화면에서 맨 위 "GitHub" 만 누르면 되는 경우(GitHub 세션이 살아 있음)에는 사용자에게 묻지 않고 눌러도 된다.

Playwright 가 없으면 한 번 설치: `mkdir -p ~/.verify-gate && cd ~/.verify-gate && npm i playwright` (설치된 Chrome 을 `channel: 'chrome'` 으로 쓴다 - 번들 Chromium 은 이 PC 에서 실행이 막힌다).

## Drive

```bash
node $V/drive.cjs open --port 40199 --path stock/asset-growth --out ~/.verify-gate/evidence/<run> --name <단계> \
     [--theme light|dark] [--width 1440] [--height 900] [--wait 6000] [--full] \
     [--scroll "<css>"] [--hover "<css>"] [--eval "<js 식>"] [--settle 800] [--locale ko|en]
```

- `--path` 는 앞의 `/` 없이 준다(`stock/x`). Git Bash 는 `/stock/x` 를 `C:/.../Git/stock/x` 로 바꾼다 - 도우미가 감지해 멈춘다(또는 `export MSYS_NO_PATHCONV=1`).
- 한 번 부르면 새 headless 창으로 열고 → 기다리고(`--wait`, htmx 조각 · Chart.js 가 늦게 뜬다) → 스크롤 · 호버 → `--eval` 실행 → 저장하고 닫는다. 단계마다 한 번씩 부른다.
- 남는 것: `<단계>.png`(뷰포트, `--full` 이면 전체) · `<단계>.txt`(`<main>` 의 보이는 글자) · `<단계>.json`(최종 URL · 제목 · HTTP 상태 · 테마 · 콘솔 오류 · eval 결과). 표준 출력에 한 줄 요약.
- 종료 코드: 0 정상 · 2 인자/설치 문제 · **3 로그인 만료**(Login) · **4 오류 화면**(HTTP ≥ 400, Whitelabel, 이동 실패).
- `--eval` 은 페이지 안에서 식 하나를 돌려 JSON 으로 남긴다. 단단한 손잡이를 쓴다: 경로, `data-*` 속성(`[data-page-section]`, `[data-sparkline]`, `[data-asset-status-stock-table]`), 캔버스 id(`#assetGrowthChart`), `Chart.getChart('<id>')` 의 설정, `getComputedStyle(...)` 의 **계산된 값**(클래스 글자가 아니라 - utilities 층이 components 층을 이긴다).
- `--locale en` 은 세션 쿠키에 남으므로 도우미가 끝나고 ko 로 되돌린다.

화면별 길은 [features/README.md](features/README.md).

대체 경로(로그인 프로필을 못 쓸 때): 사용자 Chrome 확장(claude-in-chrome) 은 `https://dev.bluesky.local:40199` 를 로그인된 채로 연다. 단 그 브라우저의 localStorage(기간 · 테마 · 눈금)는 **사용자 설정**이라 바꿨으면 되돌린다. Claude 내장 브라우저도 이 주소를 연다(로그인 화면에서 맨 위 "GitHub" 를 누른다). 포트가 달라 localStorage 는 다른 게이트와 섞이지 않는다.

## Evidence

- 위치: `~/.verify-gate/evidence/<run>/` - stop 해도 지우지 않는다. 보고할 때 이 경로와 파일 이름을 적는다.
- 증명 기준:
  - 사용자 길로 연다(사이드바 링크가 가는 경로, 사용자가 누르는 단추). htmx 조각 주소(`/stock/htmx/...`)를 직접 부르는 것은 **시간 재기 · 응답 비교용**이지 화면 증명이 아니다.
  - 동작과 결과를 함께: 바꾸기 전(stop 한 옛 코드 또는 기준 값)과 후, 또는 누르기 전 · 후 두 장.
  - 보이는 것 + 계산된 값: 스크린샷 하나로 끝내지 않는다 - `--eval` 로 그 요소의 계산된 크기 · 색 · 개수 · 차트 옵션을 함께 남긴다.
  - 라이트 · 다크 둘 다(`--theme dark`), 좁은 폭은 `--width 375`.
  - 콘솔 오류 0 을 확인한다(`.json` 의 `consoleErrors`).
  - 값이 맞는지 증명할 때는 api-stock 원본(`<launch 가 고른 api-stock 주소>/api/...`)을 따로 읽어 대조한다.

## Cleanup

```bash
python $V/control.py stop              # 이 도우미가 띄운 것만: 기록한 앱 pid(포트 주인일 때) + 띄운 maven 트리
```

- 이름으로 죽이지 않는다 - 기록한 pid 만, 그리고 포트가 닫혔는지 확인한다. 남으면 멈추고 알린다.
- 증거(`~/.verify-gate/evidence/`)와 로그인 프로필은 남긴다. 로그(`~/.verify-gate/runs/<port>.log`)는 다음 launch 가 덮는다.

## Gotchas

- **`~/.m2` SNAPSHOT 반쪽 갱신**: 다른 JVM(STS 앱 · 다른 세션 서비스)이 SNAPSHOT jar 를 잡고 있을 때 `~/.m2` 에서 `-U` 하면 메타데이터만 새것이 되어 `~/.m2` 오프라인 빌드가 전부 깨진다(2026-12-02 실제로 일어남). `-U` 는 별도 head 저장소에서 하고 `--mvn-extra` 로 넘긴다.
- **`IncompatibleClassChangeError: BlueskyClientResponseErrorHandler does not implement ... ResponseErrorHandler`**: `bluesky-client-common` jar 가 bluesky-boot 보다 옛것. 로그인이 필요한 모든 화면이 500. 저장소의 client-common 을 head 저장소에 `mvn install` 하고 그 저장소로 launch.
- api-stock 이 꺼져 있으면 화면은 뜨되 카드마다 "불러오지 못했습니다" - doctor 가 잡는다. api-stock 재기동은 06:00 이후(05:45 파이프라인).
- **화면 하나만 "불러오지 못했습니다"** 이고 doctor 는 정상이면 그 PC 의 주식 DB 에 테이블이 없는지 본다: api-stock 로그의 `relation "…" does not exist`. 스키마(`schema-alter-postgresql-stock.sql`)는 자동 적용이 아니다 - 스스로 적용하지 말고 사용자에게 알린다.
- **배포가 코드보다 늦으면** 클러스터의 api-stock 이 새 필드를 안 준다: 화면 하나만 실패하고 게이트 로그에 `... is null` NPE 가 남는다(2026-12-23 지수 비교). 결함으로 보고하기 전에 같은 코드의 api-stock 을 빈 포트에 띄워 `--stock-api https://dev.bluesky.local:40196` 으로 다시 launch 한다. `bluesky-api-stock` 에서: `mvn -o spring-boot:run -Dspring-boot.run.profiles=localdev -Dspring-boot.run.jvmArguments="-Dserver.port=40196 -Deureka.client.register-with-eureka=false -Dbluesky-boot.crypto.config=http://localhost:30101/master/bluesky-boot-crypto-default.properties <launch 와 같은 SSL 옵션>"`. eureka 옵션을 빼면 배포된 게이트가 이 api-stock 을 부른다. crypto 옵션을 빼면 DB 비밀번호가 풀리지 않는다. 끝나면 그 프로세스를 내린다.
- 첫 요청 두세 번은 느리다(JIT 데우기). 시간을 잴 때는 앞 두 번을 버린다.
- 화면이 `rangeMode=` · `activityView=` 를 저장한다 - 이 프로필 안에서만이지만, 주소에 붙여 열면 다음 단계도 그 기간으로 열린다. 기간을 정하고 싶으면 매번 주소에 준다.
- 관리(`/stock/admin`) 단추 · 시세 수집은 KIS 를 부르고 DB 를 바꾼다. 쓰지 않는다.

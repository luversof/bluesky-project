---
name: verify-dynamiccrud2
description: bluesky-web-dynamiccrud2(DB 테이블을 메뉴로 등록해 조회 · 입력 · 수정 · 삭제하는 관리 도구, 웹 화면 https://dev.bluesky.local)를 일회용 PostgreSQL 과 함께 전용 포트(기본 40198)로 띄우고, 사용자가 누르는 화면 그대로 몰아 스크린샷 · 접근성 트리 · DB 행으로 변경이 동작함을 증명할 때. "dynamiccrud2 확인", "메뉴 등록 · 목록 · 작업 폼 · 엑셀 · 변경 이력 화면 확인", dynamiccrud2 의 JTE · JS · 컨트롤러 · 어댑터를 고친 뒤 커밋 전 증거가 필요할 때.
---

# verify-dynamiccrud2

dynamiccrud2 를 **전용 포트(기본 40198) + 일회용 PostgreSQL 컨테이너** 로 띄워 화면을 몰고, 증거를 남긴 뒤 둘 다 없앤다.

- **격리**: 설정 catalog(`dynamiccrud2`) · 연결 저장소(`connectioninfo`) · 표본 DB(`verify_sample`)가 모두 그 컨테이너 안에 있다. 앱이 아는 연결은 이 셋뿐이라 입력 · 수정 · 삭제 · 메뉴 등록을 마음껏 눌러도 된다. 포트가 다르면 여러 개를 나란히 띄울 수 있다.
- 사용자가 쓰는 인스턴스(로컬 `40125`, k8s `30125`)는 진짜 catalog 를 쓴다. 띄우지도 몰지도 내리지도 않는다 - 도우미가 거부한다.
- 격리되지 **않는** 것: config server(설정 읽기)와 user 서비스(로그인 세션)는 공용 원격이다.

명령은 저장소 루트(bluesky-project)에서, Git Bash 기준.

```bash
V=.claude/skills/verify-dynamiccrud2
python $V/control.py deps|launch|doctor|sql|xlsx|stop [--port 40198]
node   $V/drive.cjs  login|seed|run ...
```

## Launch

```bash
python $V/control.py deps                    # 처음 한 번, 그리고 bluesky-boot-* · 형제 모듈이 바뀌었을 때 (약 50초)
python $V/control.py launch --run <이름>      # 약 30초. 증거 폴더 ~/.verify-dynamiccrud2/evidence/<이름>/
node   $V/drive.cjs  seed                    # 기본 메뉴 /verify/sample/product (로그인 필요)
```

- `deps`: 최신 bluesky-boot SNAPSHOT 과 이 작업 트리의 형제 모듈을 전용 저장소 `~/.verify-dynamiccrud2/m2` 에 넣는다. `~/.m2` 는 읽기만 한다. 네트워크가 필요하다.
- `launch`: 컨테이너(`postgres:19.0`, 127.0.0.1 에만 열림) → 스키마(`schema-create-postgresql-dynamiccrud2.sql`) → 표본 데이터(`seed.sql`) → 앱(`mvn -o spring-boot:run`, `localdev`) 순서로 띄운다. `ready https://dev.bluesky.local:40198/ ...` 가 나오면 준비 끝이다: `Started Application` + `GET /` 응답 + 앱이 읽는 연결 저장소가 이 컨테이너임을 확인한 뒤에만 찍는다. 실패하면 띄운 것을 스스로 치운다.
- `seed`: 프로젝트 `검증` → 메인 메뉴 `표본` → 메뉴 `상품`(입력 · 수정 · 삭제 작업, 이름 · 분류 검색칸)을 관리 API 로 만든다. 준비 단계일 뿐 메뉴 등록 화면의 증명이 아니다.
- JTE 는 고치면 바로 반영된다. Java · properties · `static/` 은 stop · launch. `main.css` 를 고쳤으면 `src/main/frontend` 에서 `npm run build` 먼저.
- 필요한 것: Docker(Rancher Desktop), hosts 의 `dev.bluesky.local`, 로컬 HTTPS 인증서 정보 `~/.verify-dynamiccrud2/keystore.json`(`{"path": "<PKCS12 파일>", "password": "..."}`, 저장소에는 넣지 않는다), 설치된 Chrome, Playwright(`~/.verify-dynamiccrud2` · `~/.verify-gate` · `~/.bluesky-qa` 중 한 곳의 `node_modules`; 없으면 `cd ~/.verify-dynamiccrud2 && npm i playwright`).

## Doctor

```bash
python $V/control.py doctor                  # 읽기만 한다. 이상하면 언제든 먼저
```

`doctor ok` 가 아니면 몰지 않는다. 보는 것: 포트 주인이 우리가 띄운 앱인지 · `GET /` · **격리**(앱의 연결 저장소 = 우리 컨테이너) · 표본 DB 응답 · 띄운 뒤 바뀐 Java/resources/pom(옛 코드로 도는 중) · 앱 로그의 ERROR.
로그인은 `drive.cjs` 가 본다(종료 코드 3).

## Login (만료되면 한 번)

```bash
node $V/drive.cjs login                      # 앱이 떠 있어야 한다
```

Chrome 창이 뜨면 **사용자가** GitHub 로 로그인한다(에이전트는 비밀번호를 넣지 않는다). 끝나면 창이 저절로 닫힌다. 계정에 `ROLE_ADMIN` 이 있어야 관리 화면이 열린다.
세션 쿠키가 `*.bluesky.local` 공용이라 로그인 프로필은 verify-gate 와 같이 쓴다(`~/.verify-gate/profile`). 몰 때는 쿠키만 빌려 새 브라우저를 열므로 화면 설정(localStorage)은 매번 처음 상태다.

## Drive

```bash
node $V/drive.cjs run --name <단계> --path verify/sample/product \
     --do "click button:상품 입력" --do "fill label:상품명 = 새 상품" --do "expect css:dialog[open]" \
     [--theme dark] [--locale en] [--width 375] [--dismiss] [--port 40198]
```

- 한 번 부르면 로그인된 새 브라우저에서 `--path` 를 열고 `--do` 를 차례로 한다. 하나라도 실패하면 거기서 멈추고 종료 코드 1.
- 대상: `button:` · `link:` · `checkbox:` 등 ARIA 역할 + 이름(정확히 일치), `label:`, `text:`, `css:`. 여럿이면 끝에 ` #2`. 동작 목록은 `drive.cjs` 머리글.
- 확인 창(`confirm`)은 받아들이고 문구를 기록한다. `--dismiss` 는 취소한다.
- `--path` 는 앞의 `/` 없이(Git Bash 가 경로로 바꾼다).
- 종료 코드: 0 정상 · 1 동작/기대 실패 · 2 인자/설치 · 3 로그인 만료 · 4 오류 화면.

DB 확인:

```bash
python $V/control.py sql --save <단계> "SELECT * FROM product WHERE id = 1"      # 표본 DB
python $V/control.py sql --db dynamiccrud2 'SELECT "name" FROM "Menu"'           # 설정 catalog
```

무엇을 어떻게 모는지는 [features/README.md](features/README.md).

## Evidence

- 위치: `~/.verify-dynamiccrud2/evidence/<run>/`. stop 해도 남는다. 보고할 때 파일 이름까지 적는다.
- 단계마다 `<단계>.png`(끝 화면) · `<단계>.aria.txt`(접근성 트리) · `<단계>.json`(동작마다 ok/FAIL, 확인 창 문구, 콘솔 오류). `sql --save` 는 `<단계>.sql.txt`, 내려받은 파일도 같은 폴더.
- 증명 기준:
  - 사용자가 누르는 길로 간다. `seed` · `/admin/api` · `sql` 로 만든 상태는 준비이지 증명이 아니다.
  - 동작과 결과를 함께: 누르기 전 화면은 `--do "shot before"`, 끝 화면은 자동.
  - 쓰기는 **화면 + DB 행** 둘 다. 거부를 증명할 때는 DB 가 그대로인 것까지.
  - `consoleErrors` 가 비었는지 본다. 화면 모양을 고쳤으면 `--theme dark` · `--width 375` 도.
  - 고친 버그는 고치기 전 코드에서 실패하는 것도 보인다.

## Cleanup

```bash
python $V/control.py stop
```

기록해 둔 maven 트리 · 앱 pid · 컨테이너 id 만 없앤다(이름으로 죽이지 않는다). DB 는 컨테이너와 함께 사라지고 증거 · 로그인 프로필 · 전용 저장소는 남는다.

## Gotchas

- **`dynamiccrud2settingDataSource` 빈 없음 · `NoSuchMethodError`** 로 launch 실패: 라이브러리가 옛것이다. `deps` 를 다시 돌린다.
- 이 스킬은 PostgreSQL 만 띄운다. MySQL/MariaDB · SQL Server 방언, Mongo 메뉴, 망복사는 여기서 증명되지 않는다 - 단위 · 통합 테스트로 확인하고 그렇게 보고한다.
- 화면 문구로 대상을 찾으므로 `messages.properties` 를 고치면 기능 지도의 이름도 고친다.

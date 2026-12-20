# bluesky-project

Spring Boot 멀티 모듈 프로젝트. 모듈은 모두 `bluesky-parent` 아래에 있다.

## 모듈 구조

- **bluesky-web-\***: 밖에서 접속하는 웹 앱
  - `bluesky-web-gate`: 주식 · 가계부 · 게시판 · 블로그 · PoE 화면
  - `bluesky-web-user`: 소셜 로그인(OAuth2)
  - `bluesky-web-dynamiccrud2`: 설정으로 만드는 CRUD 화면
  - `bluesky-web-apidocs`: API 문서 모음
- **bluesky-api-\***: 다른 앱만 부르는 안쪽 서비스(user · stock · bookkeeping · blog · board · poe). 인증을 하지 않고, 부르는 웹 앱이 `userId` 를 넘긴다. 밖에 열지 않는다
- **bluesky-client-\***, `bluesky-web-common`, `bluesky-api-common`, `bluesky-core`: 여러 앱이 함께 쓰는 코드

세션은 `bluesky-api-user` 만 Redis 에 저장한다. 웹 앱은 `bluesky-client-user` 의 `ApiSessionRepository` 로 그 API 를 불러 세션을 함께 쓴다.

## 로컬 실행

1. **git hook 연결 (PC 마다 한 번)**
   ```bash
   git config core.hooksPath .githooks
   ```
   커밋 · pull · 브랜치 이동으로 바뀐 모듈 가운데 다른 모듈이 쓰는 것을 `~/.m2` 에 설치한다(모듈만 따로 시험할 때 옛 jar 를 쓰지 않게).

2. **전체 빌드**
   ```bash
   cd bluesky-parent
   mvn.cmd install -DskipTests -Djib.skip=true
   ```
   `jib.skip` 을 빼면 이미지를 k8s 안쪽 저장소로 올리려다 실패한다.

3. **데이터베이스 테이블 만들기**: 각 모듈의 `schema-create-postgresql-*.sql` 을 실행한다. 접속 정보는 Config Server 가 준다.

4. **손대는 앱만 실행** (나머지는 k8s 에 떠 있는 것을 쓴다). 예: gate
   ```bash
   cd bluesky-web/bluesky-web-gate
   mvn.cmd spring-boot:run -Dspring-boot.run.jvmArguments="-Dspring.profiles.active=localdev -Dserver.ssl.key-store=<*.bluesky.local 인증서.p12> -Dserver.ssl.key-store-type=PKCS12 -Dserver.ssl.key-store-password=<비밀번호>"
   ```
   접속: https://dev.bluesky.local:40122 (`localdev` 포트는 40xxx)

5. **gate 의 TypeScript · CSS 를 고쳤으면 빌드**: 결과물(`src/main/resources/static`)도 커밋한다. Maven 은 이 빌드를 하지 않는다.
   ```bash
   cd bluesky-web/bluesky-web-gate/src/main/frontend
   npm run build
   ```

## 커밋 전

```bash
mvn.cmd spotless:apply
mvn.cmd spotless:check
```

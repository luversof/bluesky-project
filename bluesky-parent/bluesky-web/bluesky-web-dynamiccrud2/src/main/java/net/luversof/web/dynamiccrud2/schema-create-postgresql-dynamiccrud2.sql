-- dynamiccrud2 설정 catalog (PostgreSQL). 설계: 모듈 루트 DESIGN.md
-- 묶음(aggregate): Project · MainMenu · Menu(+MenuQuery) · DbTable(+DbField) · ChangeLog

CREATE TABLE "Project" (
	"id" UUID NOT NULL PRIMARY KEY,
	-- 주소 첫 단계(/{code}/...). 영문 소문자 · 숫자 · -, admin 등 앱 경로는 못 쓴다(앱이 검사)
	"code" VARCHAR(50) NOT NULL,
	"name" VARCHAR(100) NOT NULL,
	"displayOrder" INTEGER NOT NULL DEFAULT 0,
	"enableDisplay" BOOLEAN NOT NULL DEFAULT TRUE,
	"createdDate" TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE UNIQUE INDEX uk_project_code ON "Project" ("code");

CREATE TABLE "MainMenu" (
	"id" UUID NOT NULL PRIMARY KEY,
	"project_id" UUID NOT NULL,
	-- 주소 둘째 단계, 프로젝트 안에서 유일
	"code" VARCHAR(50) NOT NULL,
	"name" VARCHAR(100) NOT NULL,
	"displayOrder" INTEGER NOT NULL DEFAULT 0,
	"enableDisplay" BOOLEAN NOT NULL DEFAULT TRUE,
	"createdDate" TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_mainMenu_projectId ON "MainMenu" ("project_id");
CREATE UNIQUE INDEX uk_mainMenu_projectId_code ON "MainMenu" ("project_id", "code");

-- 대상 DB 테이블. 같은 테이블을 쓰는 메뉴들이 필드(DbField)를 공유한다.
CREATE TABLE "DbTable" (
	"id" UUID NOT NULL PRIMARY KEY,
	-- connectionInfo 의 connection 이름
	"connectionName" VARCHAR(100) NOT NULL,
	"catalogName" VARCHAR(128),
	"schemaName" VARCHAR(128),
	"tableName" VARCHAR(128) NOT NULL,
	-- 마지막 "컬럼 다시 읽기" 시각
	"columnsReadDate" TIMESTAMP WITH TIME ZONE,
	"createdDate" TIMESTAMP WITH TIME ZONE NOT NULL,
	-- 사람이 정하는 테이블 단위 설정(DbTable.options 접근자). 새 설정은 칸을 늘리지 않고 여기 키로
	"options" JSONB
);

-- catalog · schema 는 DB 마다 없을 수 있어(NULL) 빈 문자열로 맞춰 유일성을 건다
CREATE UNIQUE INDEX uk_dbTable_location ON "DbTable" ("connectionName", COALESCE("catalogName", ''), COALESCE("schemaName", ''), "tableName");

-- 테이블 단위 필드 메타. PK · unique 는 저장하지 않고 쓸 때 DB 에서 읽는다.
CREATE TABLE "DbField" (
	"dbTable_id" UUID NOT NULL,
	"columnName" VARCHAR(128) NOT NULL,
	-- 계산 · 함수 결과처럼 DB 에 없는 조회 전용 필드
	"virtual" BOOLEAN NOT NULL DEFAULT FALSE,
	"dbComment" VARCHAR(1000),
	-- DB 가 알려 준 타입 이름(예: varchar, int4)
	"dataType" VARCHAR(100),
	"autoIncrement" BOOLEAN NOT NULL DEFAULT FALSE,
	-- 다시 읽었을 때 DB 에서 사라진 컬럼(지우지 않고 표시)
	"missingInDb" BOOLEAN NOT NULL DEFAULT FALSE,
	"displayOrder" INTEGER NOT NULL DEFAULT 0,
	-- 사람이 정하는 설정(DbField.options 접근자, 새 설정은 칸 대신 여기 키로). 키: label(화면 제목 = 쿼리 별칭 → label → dbComment → columnName) ·
	--   inputType(TEXT · NUMBER · DATE · DATETIME · BOOLEAN · TEXTAREA) · required · maxLength · sortable · sortableUserSet(사용자가 바꿨으면
	--   "컬럼 다시 읽기" 가 덮어쓰지 않는다) · updatable(수정 작업에서 바꿀 수 있는가, PK · unique · 자동 증가는 처음에 false, 없으면 앱이 처음 쓸 때
	--   다시 읽어 채운다) · updatableUserSet · valueOptions(한 줄에 "저장값=표시" - 목록은 표시 글자, 검색 · 입력은 셀렉트) ·
	--   dateFormat(날짜 · 일시 목록 표시 형식, DateTimeFormatter 패턴)
	"options" JSONB,
	PRIMARY KEY ("dbTable_id", "columnName")
);

CREATE TABLE "Menu" (
	"id" UUID NOT NULL PRIMARY KEY,
	"mainMenu_id" UUID NOT NULL,
	-- 주소 셋째 단계, 메인 메뉴 안에서 유일
	"code" VARCHAR(50) NOT NULL,
	-- 메뉴 등록 때 고른 기준 테이블
	"dbTable_id" UUID NOT NULL,
	"name" VARCHAR(100) NOT NULL,
	-- 역할 문자열 하나(예: ROLE_ADMIN). NULL = 로그인한 사용자 누구나
	"authority" VARCHAR(50),
	-- 사람이 정하는 설정(Menu.options 접근자). 키: pageSize · enableExcel · listHidden(사용 화면 목록에서 뺄 결과 이름, 한 줄에 하나,
	--   자세히 · 수정 · 엑셀에는 보임) · searchSettings(화면에서 고른 검색칸 · 통합 검색 컬럼 {"fields":[{"label","operator"}],"keyword":[label]})
	"options" JSONB,
	"enableDisplay" BOOLEAN NOT NULL DEFAULT TRUE,
	"displayOrder" INTEGER NOT NULL DEFAULT 0,
	"createdDate" TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_menu_mainMenuId ON "Menu" ("mainMenu_id");
CREATE INDEX idx_menu_dbTableId ON "Menu" ("dbTable_id");
CREATE UNIQUE INDEX uk_menu_mainMenuId_code ON "Menu" ("mainMenu_id", "code");

-- 메뉴의 작업. READ 는 메뉴당 1개, INSERT · UPDATE · DELETE 는 N 개.
CREATE TABLE "MenuQuery" (
	"id" UUID NOT NULL PRIMARY KEY,
	"menu_id" UUID NOT NULL,
	-- READ · INSERT · UPDATE · DELETE
	"kind" VARCHAR(10) NOT NULL,
	"name" VARCHAR(100) NOT NULL,
	-- :name 파라미터를 쓴 쿼리 원문(저장 시 고치지 않는다)
	"queryText" TEXT NOT NULL,
	-- 파라미터 이름별 설정(역할 · 필수 · 입력 형식 · 기본값)
	"paramSettings" JSONB,
	-- 작업 실행 권한. NULL = 메뉴 권한을 따른다
	"authority" VARCHAR(50),
	"displayOrder" INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX idx_menuQuery_menuId ON "MenuQuery" ("menu_id");
CREATE UNIQUE INDEX uk_menuQuery_menuId_read ON "MenuQuery" ("menu_id") WHERE "kind" = 'READ';

-- 입력 · 수정 · 삭제 실행 이력
CREATE TABLE "ChangeLog" (
	"id" UUID NOT NULL PRIMARY KEY,
	"menu_id" UUID NOT NULL,
	"menuQuery_id" UUID NOT NULL,
	"username" VARCHAR(100) NOT NULL,
	"bindValues" JSONB,
	"affectedRows" INTEGER NOT NULL,
	"createdDate" TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_changeLog_menuId_createdDate ON "ChangeLog" ("menu_id", "createdDate");

-- 설정 변경 이력(관리 화면). changes = {항목: {"before", "after"}} 바뀐 항목만. 필드 변경은 targetId = DbTable id(메뉴 · 프로젝트 없음)
CREATE TABLE "SettingLog" (
	"id" UUID NOT NULL PRIMARY KEY,
	"project_id" UUID,
	"menu_id" UUID,
	"target" VARCHAR(20) NOT NULL,
	"targetId" UUID,
	"targetName" VARCHAR(200),
	"action" VARCHAR(20) NOT NULL,
	"username" VARCHAR(100) NOT NULL,
	"changes" JSONB,
	"createdDate" TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_settingLog_menuId_createdDate ON "SettingLog" ("menu_id", "createdDate");
CREATE INDEX idx_settingLog_projectId_createdDate ON "SettingLog" ("project_id", "createdDate");
CREATE INDEX idx_settingLog_targetId_createdDate ON "SettingLog" ("targetId", "createdDate");

-- 망복사 서명 키. 행 하나(id = default)를 앱이 처음 쓸 때 만든다. 개인 키로 보내는 표에 서명하고, 받는 망은 이 망 공개 키(내보내기 화면에 보임)를
-- 자기 설정 bluesky.dynamiccrud2.netcopy-sources.<이름>.public-key 에 적어 확인한다. 키는 Base64(Ed25519 PKCS#8 · X.509)
CREATE TABLE "NetCopyKey" (
	"id" VARCHAR(20) NOT NULL PRIMARY KEY,
	"privateKey" TEXT NOT NULL,
	"publicKey" TEXT NOT NULL,
	"createdDate" TIMESTAMP WITH TIME ZONE NOT NULL
);

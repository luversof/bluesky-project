<%-- 가이드 본문(한국어). 화면 문구(messages.properties)와 같은 이름을 쓴다 - 문구를 바꾸면 여기도 맞출 것.
     탭(사용자 결정 12-02): 위는 설정(관리 화면) · 사용 화면, 그 안은 만드는 순서 · 화면 기능별 작은 탭. 탭 칸 id 는 주소 #id 로도 열린다(menu/guide 스크립트).
     setup: 설정 탭은 관리 권한(ROLE_ADMIN 이상)일 때만 - 아니면 사용 화면만, 설정 쪽으로 가는 링크는 글자로(사용자 결정 12-03) --%>
@param boolean setup
<div data-guide-tabs>
	@if(setup)
	<div class="tabs tabs-box w-fit mb-4" role="tablist" aria-label="가이드">
		<button type="button" class="tab" role="tab" aria-selected="true" aria-controls="setup">설정(관리 화면)</button>
		<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use-screen">사용 화면</button>
	</div>

	<div id="setup" role="tabpanel" aria-label="설정(관리 화면)">
		<section id="structure">
	<h2>구조</h2>
	<p>DB 테이블 하나를 목록 · 검색 · 입력 · 수정 · 삭제 화면으로 만들어 줍니다. 화면은 세 단계로 묶습니다.</p>
	<ul>
		<li><b>프로젝트</b> › <b>메인 메뉴</b> › <b>메뉴</b>. 사용 화면 주소는 <code>/프로젝트/메인 메뉴/메뉴</code>(각 주소 이름)입니다.</li>
		<li><b>메뉴</b> 하나는 기준 테이블 하나, 목록을 읽는 <b>조회 쿼리</b> 하나, 필요한 만큼의 <b>입력 · 수정 · 삭제 쿼리</b>로 이루어집니다.</li>
		<li>테이블의 컬럼을 어떻게 보일지(라벨 · 입력 형식 · 값 목록 등)는 <b>테이블 필드 관리</b>에서 정하고, 같은 테이블을 쓰는 메뉴끼리 함께 씁니다.</li>
	</ul>
			<p class="hint">아래 단계 순서대로 만듭니다. 상단 <b>관리</b>에서 시작합니다.</p>
		</section>

		<div data-guide-tabs>
			<div class="tabs tabs-box w-fit guide-subtabs" role="tablist" aria-label="설정 단계">
				<button type="button" class="tab" role="tab" aria-selected="true" aria-controls="start">1. 프로젝트 · 메뉴 만들기</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="query">2. 조회 쿼리 · 검색</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="edit">3. 입력 · 수정 · 삭제</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="fields">4. 테이블 필드</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="manage">이력 · 망복사 · JSON</button>
			</div>

			<div id="start" role="tabpanel" aria-label="1. 프로젝트 · 메뉴 만들기">
				<section>
					<h2>1. 프로젝트 · 메뉴 만들기</h2>
	<ol>
						<li>상단 <b>관리</b> → 프로젝트 목록 맨 아래 <b>+ 프로젝트 추가</b>(이름 · 주소 이름).</li>
						<li>프로젝트를 고르고 <b>+ 메인 메뉴 추가</b>.</li>
						<li>메인 메뉴 아래 <b>+ 메뉴 추가</b>에서 connection 과 테이블을 고르면 조회 쿼리와 필드가 자동으로 만들어집니다.</li>
						<li>메뉴 이름을 눌러 메뉴 관리 화면으로 갑니다(다음 단계). 제목 옆 주소를 누르면 사용 화면이 열립니다.</li>
	</ol>
					<p class="hint">추가 칸 옆 <b>?</b> 에 무엇을 넣는지 설명이 있습니다. 주소 이름은 영문 소문자 · 숫자 · - 로 씁니다. 바꾸면 예전 주소로는 열리지 않습니다.</p>
					<p class="hint">메인 메뉴가 많으면 이름 앞 꺾쇠로 접고, 프로젝트 이름 앞 단추로 모두 접기 · 펼치기를 합니다(이 브라우저에 기억). ⠿ 를 끌어 순서를 바꿉니다.</p>
				</section>
				<section id="access">
					<h2>권한</h2>
					<ul>
						<li><b>권한</b>(메뉴): 역할 하나(예: <code>ROLE_ADMIN</code>). 비우면 <code>ROLE_USER</code> 입니다.</li>
						<li><b>실행 권한</b>(쿼리마다): 비우면 메뉴 권한을 따릅니다.</li>
						<li>역할은 <code>ROLE_MASTER</code> &gt; <code>ROLE_ADMIN</code> &gt; <code>ROLE_USER</code> 순으로 위 역할이 아래 역할을 포함합니다. 관리 화면은 <code>ROLE_ADMIN</code> 이상만 엽니다.</li>
					</ul>
				</section>
				<section>
					<h2>숨기기 · 메뉴 복사</h2>
					<ul>
						<li><b>숨기기</b>(눈 아이콘): 메뉴는 메뉴 목록에서 빠지고 주소로도 열리지 않습니다. 프로젝트 · 메인 메뉴를 숨기면 그 아래 메뉴까지 빠집니다.</li>
						<li><b>메뉴 복사</b>: 쿼리 · 검색 설정까지 그대로, 숨김 상태로 만듭니다. 고친 뒤 보이게 켜세요.</li>
					</ul>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#query">다음: 2. 조회 쿼리 · 검색 →</a></p>
			</div>

			<div id="query" role="tabpanel" aria-label="2. 조회 쿼리 · 검색" hidden>
				<section id="read">
	<h2>조회 쿼리</h2>
	<p>메뉴를 만들 때 고른 테이블로 자동으로 만들어진 조회 쿼리를 메뉴 관리 화면에서 다듬습니다.</p>
	<ul>
		<li><b>조회(READ)</b>: 목록을 읽는 SELECT. 메뉴마다 하나입니다. 페이지 · 정렬 · 검색 조건은 쿼리를 고치지 않고 붙습니다.</li>
		<li><b>쿼리 테스트</b>: 실행하지 않고 DB 에 검사만 받아 파라미터 · 결과 컬럼 표를 다시 만듭니다. 저장할 때도 같은 검사를 하며, 문제가 있으면 저장되지 않습니다.</li>
		<li><b>기본 쿼리 다시 만들기</b>(쿼리 편집): 테이블 컬럼이 바뀌었을 때 지금 테이블에 맞는 초안으로 바꿉니다.</li>
		<li><b>목록 표시 여부</b>(메뉴 관리): 조회 결과 칸마다 목록에 보일지 고릅니다. 숨긴 칸은 목록과 행 자세히에서 빠지고 수정에는 보입니다. ⠿ 로 칸 순서를 바꾸면 조회 쿼리의 SELECT 순서가 바뀝니다.</li>
						<li>메뉴마다 열 제목을 다르게 하려면 조회 쿼리에서 별칭을 씁니다(<a class="link link-hover" href="#fields">4. 테이블 필드</a>의 라벨 참고).</li>
	</ul>
				</section>
				<section id="search">
	<h2>검색 설정</h2>
	<p>조회 쿼리를 고치지 않고 목록 위에 검색칸을 둡니다. <b>+ 검색칸 추가</b>로 결과 컬럼을 고르고, ⠿ 로 순서를 바꿉니다.</p>
	<ul>
		<li><b>검색 방식</b>: 부분 일치 · 앞부분 일치 · 완전 일치 · 범위. 고른 방식이 인덱스를 쓰는지 배지로 보입니다(부분 · 앞부분 일치는 쓰지 못합니다). 인덱스를 쓰지 못하는 검색칸 · 통합 검색이 있으면 메뉴 관리 제목 아래에 경고가 보입니다 - 사용 화면 조회는 <a class="link link-hover" href="#use">10초 시간 제한</a>이 있습니다.</li>
		<li><b>고르기</b>: 검색칸을 무엇으로 채울지.
			<ul>
				<li><b>직접 입력</b>: 입력칸</li>
				<li><b>값 목록</b>: 테이블 필드 관리의 값 목록 셀렉트(값 목록이 있는 필드만)</li>
				<li><b>DB 값 전체</b>: 그 컬럼에 실제로 있는 값의 셀렉트(최대 200개, 넘으면 입력칸)</li>
				<li><b>검색용 값 목록</b>: 검색에만 쓰는 <code>저장값=표시</code> 목록(일부 값만 고르게 할 때)</li>
			</ul>
			셀렉트로 고르면 완전 일치로 찾습니다.
		</li>
		<li><b>필수</b>: 그 칸을 채워 검색해야 목록이 보입니다. 비어 있으면 조회하지 않고 안내만 보입니다(엑셀 · JSON 도 같음).</li>
		<li><b>통합 검색 대상</b>: 검색어 하나로 고른 글자 컬럼들을 함께 찾습니다(대소문자 무시).</li>
	</ul>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#edit">다음: 3. 입력 · 수정 · 삭제 →</a></p>
			</div>

			<div id="edit" role="tabpanel" aria-label="3. 입력 · 수정 · 삭제" hidden>
				<section id="actions">
	<h2>입력 · 수정 · 삭제</h2>
	<ul>
						<li>메뉴 관리의 쿼리 설정에서 <b>입력 추가</b> · <b>수정 추가</b> · <b>삭제 추가</b>를 누르면 테이블에 맞는 쿼리 초안이 레이어로 열립니다. 쿼리 이름이 사용 화면의 단추 이름이 됩니다.</li>
		<li>값은 <code>:이름</code> 파라미터로 받습니다. 파라미터마다 <b>역할</b>을 정합니다.
			<ul>
								<li><b>입력</b>: 입력 · 수정 폼에서 받는 값(필수 · 기본값도 여기서)</li>
				<li><b>행 키(선택한 행에서)</b>: 목록에서 고른 행의 값(수정 · 삭제 대상)</li>
				<li><b>검색</b>: 조회 쿼리의 검색칸(사용 화면 위쪽)</li>
			</ul>
		</li>
		<li>WHERE 에 파라미터가 없는 UPDATE · DELETE(전체 행을 바꾸는 쿼리)는 저장하지 않습니다.</li>
						<li>행 키가 없는 입력 쿼리에는 사용 화면에 <b>엑셀로 (쿼리 이름)</b> 단추가 함께 생깁니다(<a class="link link-hover" href="#use-excel">엑셀</a>).</li>
	</ul>
				</section>
				<section id="query-run">
	<h2>쿼리 실행</h2>
	<p>메뉴 관리의 쿼리 설정 카드에서 <b>쿼리 실행</b>을 누르면 레이어가 열립니다. 작업으로 저장하지 않고 이 메뉴의 연결로 쿼리를 실행해 봅니다. 메뉴 관리 권한이 있어야 쓸 수 있습니다.</p>
	<ul>
		<li><b>조회 실행</b>: SELECT · WITH(Mongo 는 find)만 실행합니다. 건수는 세지 않고 앞 100행까지 보이며, 걸린 시간을 함께 보입니다. 처음 입력칸에는 메뉴의 조회 쿼리가 들어 있습니다.</li>
		<li><code>:이름</code> 파라미터가 있으면 입력칸이 생깁니다. 빈 칸은 NULL 로 넣으니 값을 넣고 다시 실행하세요.</li>
		<li><b>변경 검사</b>: <code>;</code> 로 이은 INSERT · UPDATE · DELETE 여러 문장(여러 줄 데이터 넣기 등)을 실행한 뒤 <b>되돌려</b> 문장마다 고치는 테이블과 행 수를 보입니다. 아직 반영되지 않습니다.
			<ul>
				<li>UPDATE · DELETE 에는 WHERE 가 있어야 합니다. 조회 문장 · DROP · TRUNCATE · ALTER 같은 그 밖의 문장은 막습니다.</li>
				<li>SQL 연결만 됩니다(Mongo 는 지원하지 않음).</li>
			</ul>
		</li>
		<li><b>반영</b>: 검사가 통과하면 나옵니다. 확인창에 지금 망 이름(설정 <code>net-name</code>, 예: [RC])이 보이니 확인하고 누르세요. 문장 전부가 한 번에 반영되거나, 하나라도 실패하면 전부 취소됩니다. 검사한 뒤 쿼리를 고치면 반영되지 않으니 다시 검사하세요.</li>
		<li>반영한 쿼리(문장 · 행 수)는 <a class="link link-hover" href="#history">변경 이력</a>에 <b>쿼리 실행(변경)</b>으로 남습니다. 되돌리기는 없으니, 되돌릴 쿼리는 직접 준비하세요.</li>
		<li>검사도 실제로 실행한 뒤 되돌리는 것이라 자동 증가 번호는 건너뛸 수 있고, DB 밖으로 나가는 부작용(연결 서버 호출 등)은 되돌리지 못합니다.</li>
	</ul>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#fields">다음: 4. 테이블 필드 →</a></p>
			</div>

			<div id="fields" role="tabpanel" aria-label="4. 테이블 필드" hidden>
				<section>
	<h2>테이블 필드 관리</h2>
					<p>메뉴 관리 화면의 <b>테이블 필드 관리</b> 단추로 엽니다. 메뉴가 아니라 <b>테이블 단위</b> 설정이라, 같은 테이블을 쓰는 메뉴끼리 함께 바뀝니다(화면 위에 함께 쓰는 메뉴가 보입니다). 컬럼마다 정합니다.</p>
	<ul>
						<li><b>라벨</b>: 열 제목과 입력칸 이름. 비우면 DB 주석, 그것도 없으면 컬럼 이름. 메뉴마다 제목이 달라야 하면 조회 쿼리에서 별칭으로 정합니다 - 작은따옴표 별칭(<code>game AS 'game'</code>, <code>name AS '프로모션명'</code>)과 한글 · 띄어쓰기가 든 별칭은 라벨보다 먼저 씁니다.</li>
		<li><b>입력 형식</b>: 글자 · 여러 줄 · 숫자 · 날짜 · 일시 · 참거짓. 입력칸 모양, 검색 방식, 목록 모양(숫자 · 참거짓은 오른쪽 정렬)을 정합니다.</li>
		<li><b>최대 길이</b>: 입력 · 수정 화면에서 칠 수 있는 글자 수.</li>
		<li><b>값 목록</b>: 한 줄에 <code>저장값=표시</code>(예: <code>1=사용</code>). 목록에는 표시 글자가 보이고(원래 값은 마우스를 올리면), 입력칸은 셀렉트가 됩니다. 숫자뿐 아니라 글자 값도 됩니다.</li>
		<li><b>날짜 형식</b>: 날짜 · 일시 필드가 목록에 보이는 모양(예: <code>yyyy.MM.dd</code>, <code>yyyy-MM-dd HH:mm</code>).</li>
		<li><b>placeholder</b>: 입력 · 수정 · 검색칸이 비어 있을 때 흐리게 보이는 예시 글자(예: <code>2026-12-01</code>). 값으로 저장되지 않습니다.</li>
		<li><b>도움말</b>: 입력 · 수정 폼에서 라벨 옆 ⓘ 에 마우스를 올리면 보이는 설명.</li>
		<li><b>정렬 허용</b>: 목록에서 열 제목을 눌러 정렬할 수 있게 합니다. 처음엔 인덱스 첫 컬럼만 켜지고, 인덱스를 쓰는지 함께 보여 줍니다.</li>
		<li><b>수정</b>: 수정 작업에서 값을 바꿀 수 있는지. PK · unique · 자동 증가는 처음에 꺼져 있습니다.</li>
		<li><b>망복사 행 구분 칸</b>(테이블마다): 다른 망으로 데이터를 복사할 때 받는 망에 같은 행이 있는지 가리는 칸(<a class="link link-hover" href="#netcopy">망복사</a>). 자동 증가가 아닌 PK · 유니크 키가 있으면 그것을 쓰고, 둘 다 없을 때만 씁니다.</li>
	</ul>
					<p class="hint">칸이 많아 <b>기본 · 목록 표시 · 입력 도움</b> 탭으로 나뉩니다. 고친 칸은 테두리 색이 바뀌고(숨은 탭에 고친 칸이 있으면 탭에 점), 표 아래 <b>저장</b>을 누르면 고친 필드를 한 번에 저장합니다(저장하지 않고 화면을 떠나면 묻습니다).</p>
	<p class="hint">값 목록 · 날짜 형식은 보이는 모양만 바꿉니다. 엑셀 · JSON · 변경 이력은 저장값 그대로입니다. 테이블 컬럼이 바뀌면 <b>컬럼 다시 읽기</b>를 누르세요(직접 바꾼 정렬 허용 · 수정은 덮어쓰지 않습니다).</p>
				</section>
				<p class="guide-next"><a class="link link-hover" href="#manage">다음: 이력 · 망복사 · JSON →</a></p>
			</div>

			<div id="manage" role="tabpanel" aria-label="이력 · 망복사 · JSON" hidden>
				<section id="history">
	<h2>변경 이력</h2>
	<ul>
		<li><b>메뉴 설정 변경</b>: 관리 화면에서 바꾼 메뉴 · 쿼리 · 검색 · 필드 설정(누가 · 언제 · 이전 → 이후).</li>
		<li><b>데이터 변경</b>: 사용 화면에서 입력 · 수정 · 삭제한 기록. 작업 · 사용자 · 기간으로 거릅니다.</li>
		<li><b>망복사</b>: 보낸 망에는 "망복사 보냄"(보낸 망 · 메뉴), 받는 망에는 바뀐 설정 · 데이터가 <code>누른 사람 (sb망 복사)</code>(보낸 망 이름) 이름으로 남습니다.</li>
	</ul>
				</section>
				<section id="netcopy">
	<h2>망복사</h2>
	<p>한 망의 메뉴 설정이나 데이터를 다른 망 dynamiccrud2 로 옮깁니다. 대상 망 · 보내는 망은 설정(<code>bluesky.dynamiccrud2.netcopy-*</code>)에 적은 것만 쓰고, 없으면 내보내기 단추가 없습니다. 파일을 주고받지 않고, 화면에서 고르면 받는 망이 먼저 검사한 결과를 보여 주고 확인하면 저장합니다.</p>
	<ul>
		<li><b>설정 복사</b>: 관리 화면 프로젝트 이름 줄 오른쪽 <b>○○망으로 내보내기</b> → 메뉴 고르기 → <b>검사</b> → <b>복사</b>. 프로젝트 · 메인 메뉴 · 메뉴(쿼리 · 검색 · 목록 표시 여부 · 권한 · 숨김)와 기준 테이블의 필드 설정을 주소 이름이 같은 것끼리 맞춰 옮깁니다. 받는 망에만 있는 입력 · 수정 · 삭제 쿼리는 지워집니다.</li>
		<li><b>데이터 복사</b>: 사용 화면 목록에서 행을 체크 → <b>○○망으로 내보내기</b> → <b>검사</b> → <b>복사</b>. 고른 행을 기준 테이블에서 다시 읽어 테이블 칸 전체를 보냅니다(조인 · 계산 칸 제외). 받는 망에 같은 주소의 메뉴가 있어야 합니다(설정 복사 먼저).</li>
		<li><b>검사 결과</b>: 항목마다 새로 생김 · 바뀜(바뀌는 칸) · 같음 · 불가(사유). 불가는 맨 위에 모아 보이고, 복사할 때 뺍니다. 설정은 하나라도 저장에 실패하면 아무것도 저장하지 않고, 데이터는 행마다 저장해 실패한 행만 남습니다.</li>
		<li><b>복사 방식</b>(데이터):
			<ul>
				<li><b>같은 행이면 고치고 없으면 넣기</b>(기본): 받는 망에서 같은 행을 자동 증가가 아닌 PK → 유니크 키 → 테이블의 <b>망복사 행 구분 칸</b> 순으로 찾습니다. 자동 증가 칸 · Mongo ObjectId <code>_id</code> 는 망마다 달라 쓰지 않습니다.</li>
				<li><b>늘 새로 넣기</b>: 같은 행인지 보지 않고 모두 새 행으로 넣습니다(자동 증가 칸은 받는 망이 매김). 로그처럼 쌓이는 테이블이나 같은 행을 가릴 칸이 없는 테이블에 씁니다. 같은 행을 두 번 보내면 두 번 들어갑니다.</li>
			</ul>
		</li>
		<li><b>권한</b>: 보내는 망에서 <code>ROLE_ADMIN</code> 이상만 단추가 보이고 보낼 수 있습니다. 받는 망에는 로그인하지 않아도 됩니다 - 받는 망은 보내는 망이 서명한 요청인지만 확인합니다.</li>
	</ul>
					<p class="hint">불가 사유는 대부분 받는 망 DB · 데이터 차이입니다(테이블 · 컬럼 · 컬렉션이 없음, 연결 실패, DB 종류별 문법 차이 등). 받는 망에 맞게 쿼리를 고치거나 DB 를 맞춘 뒤 다시 보내세요.</p>
				</section>
				<section id="json">
	<h2>JSON 호출</h2>
	<p>화면 대신 JSON 으로 조회 · 실행합니다. 로그인한 세션(쿠키)으로 부르고, 화면과 같은 권한 · 검사를 거칩니다.</p>
	<ul>
						<li>조회: <code>GET /프로젝트/메인 메뉴/메뉴/api</code>(검색 파라미터는 화면과 같음). 시간 제한 · 몰림 제한도 사용 화면과 같습니다(앞 조회를 멈추지는 않습니다).</li>
		<li>작업: <code>POST …/api/action/{쿼리 id}</code>, 본문 <code>{"inputs": {...}, "rows": [...]}</code></li>
		<li>메뉴마다 주소 · 파라미터 · 예시는 메뉴 관리 화면의 <b>JSON 호출</b> 카드에 있습니다.</li>
		<li>관리(프로젝트 · 메인 메뉴 · 메뉴 · 쿼리 · 검색 설정 · 필드 · 변경 이력 · 되돌리기)도 <code>/admin/api/…</code> 로 부를 수 있습니다(설정 관리 권한).</li>
	</ul>
	<p>모든 JSON 호출의 주소 · 본문 · 응답은 <a class="link link-hover" href="/swagger-ui.html">API 문서(Swagger UI)</a>에서 보고 바로 시험할 수 있습니다(위 목록에서 사용 화면 · 관리 묶음을 고름).</p>
				</section>
			</div>
		</div>
	</div>
	@endif

	<div id="use-screen" role="tabpanel" aria-label="사용 화면" hidden="${setup}">
		<p class="mb-4"><b>전체 메뉴</b>(왼쪽 위 로고, 또는 상단 프로젝트 목록 맨 아래 <b>전체 메뉴 보기</b>)에서 메뉴를 고르면 열리는, 데이터를 보고 고치는 화면입니다. 주소는 <code>/프로젝트/메인 메뉴/메뉴</code> 입니다.</p>
		<div data-guide-tabs>
			<div class="tabs tabs-box w-fit guide-subtabs" role="tablist" aria-label="사용 화면 기능">
				<button type="button" class="tab" role="tab" aria-selected="true" aria-controls="use-nav">메뉴 이동</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use">검색 · 목록</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use-edit">입력 · 수정 · 삭제</button>
				<button type="button" class="tab" role="tab" aria-selected="false" aria-controls="use-excel">엑셀</button>
			</div>

			<div id="use-nav" role="tabpanel" aria-label="메뉴 이동">
				<section>
					<h2>메뉴 이동</h2>
					<ul>
						<li>왼쪽은 그 프로젝트의 메뉴입니다. 상단 프로젝트 이름을 누르면 볼 수 있는 다른 프로젝트로 바꾸고, 그 목록 맨 아래 <b>전체 메뉴 보기</b>(또는 왼쪽 위 로고)는 모든 프로젝트 · 메뉴를 한 화면에 보입니다.</li>
						<li><b>전체 메뉴 화면</b>: 프로젝트 카드가 화면 폭에 맞게 1 ~ 3열로 놓입니다. 카드 제목 줄(앞 꺾쇠)을 눌러 접고 펼치며(이 브라우저에 기억), 하나를 펼치거나 접어도 다른 카드는 자기 열에 그대로 있고 아래만 밀립니다. 오른쪽 위 <b>모두 접기 · 펼치기</b>로 한꺼번에 바꾸면 카드를 처음 순서대로 다시 놓습니다. 위 찾기 칸에 프로젝트 · 메인 메뉴 · 메뉴 이름을 치면 맞는 메뉴만 남고 맞는 프로젝트는 펼쳐 보이며, 찾기를 비우면(Esc) 기억한 접힘으로 돌아갑니다. 이름 옆 숫자는 그 프로젝트의 메뉴 수입니다.</li>
						<li>상단 오른쪽 <b>관리</b>(관리 권한이 있을 때) · <b>가이드</b>는 그 화면에 있을 때만 켜집니다. 사용 화면에서는 켜지지 않고, 지금 위치는 왼쪽 위 프로젝트 이름이 보입니다.</li>
						<li><b>메인 메뉴 접기</b>: 메인 메뉴 이름(앞 꺾쇠)을 눌러 접고, 맨 위 <b>&lt;</b> 옆 단추로 모두 접기 · 펼치기를 합니다. 이 브라우저에 기억하고, 지금 메뉴가 든 메인 메뉴는 늘 펼칩니다.</li>
						<li><b>왼쪽 메뉴 접기</b>: 맨 위 <b>&lt;</b> 단추로 왼쪽 메뉴를 통째로 접습니다. 접기 단추는 왼쪽 메뉴에 마우스를 올리면 보입니다.</li>
						<li><b>왼쪽 메뉴 폭</b>: 처음엔 가장 긴 메뉴 이름에 맞춥니다(너무 길면 줄바꿈). 오른쪽 경계를 끌면 폭이 바뀌고 이 브라우저에 기억합니다. 경계를 두 번 누르면 이름에 맞춘 폭으로 돌아갑니다(키보드는 경계에서 ← →).</li>
						<li><b>즐겨찾기</b>: 메뉴나 상단 프로젝트 목록의 프로젝트에 마우스를 올리면 보이는 별을 누르면, 그 목록 맨 위 <b>즐겨찾기</b> 묶음에 한 번 더 보입니다(원래 자리 · 순서는 그대로). 묶음의 메뉴 아래에는 어느 메인 메뉴 것인지 작게 보입니다. 별을 다시 누르면 뺍니다. 이 브라우저에만 기억합니다.</li>
						<li>다른 메뉴로 옮길 때 같은 메인 메뉴 안이면 지금 검색 조건을 그대로 가져갑니다.</li>
					</ul>
				</section>
			</div>

			<div id="use" role="tabpanel" aria-label="검색 · 목록" hidden>
				<section>
					<h2>검색 · 목록</h2>
					<ul>
						<li>검색칸 · 통합 검색으로 찾고, 정렬 허용 열의 제목을 눌러 정렬합니다. 페이지 크기는 메뉴 관리의 기본 정보에서 정합니다.</li>
						<li>줄 끝 자세히 아이콘을 누르면 그 행의 칸 전체(목록에서 숨긴 칸 제외)를 세로로 봅니다. 거기서 바로 수정 · 삭제할 수도 있습니다.</li>
						<li>필수 검색칸이 있는 메뉴는 그 칸을 채워 검색해야 목록이 보입니다.</li>
					</ul>
				</section>
				<section id="use-limit">
					<h2>검색 시간 제한</h2>
					<p>목록 조회(건수 + 한 페이지)는 <b>10초</b> 안에 끝나야 합니다. 넘으면 조회를 멈추고 안내가 보이니, 인덱스를 쓰는 검색칸으로 조건을 좁혀 다시 검색하세요. 인덱스를 쓰지 못하는 검색칸 · 통합 검색이 있으면 검색 줄 아래에 미리 알려 줍니다.</p>
					<ul>
						<li>같은 화면을 다시 조회하면(다시 검색 · 새로 고침) 앞에서 돌던 조회는 멈춥니다. 느린 조회가 쌓여 화면이 안 뜨지 않게 하려는 것입니다.</li>
						<li>한 연결에 조회가 몰리면(동시에 5개) 잠시 뒤 다시 검색하라는 안내가 보입니다.</li>
						<li>@if(setup)<a class="link link-hover" href="#json">JSON 호출</a>@else JSON 호출@endif도 시간 제한 · 몰림 제한은 같습니다(앞 조회를 멈추지는 않습니다). 엑셀 내려받기는 30초입니다.</li>
					</ul>
				</section>
			</div>

			<div id="use-edit" role="tabpanel" aria-label="입력 · 수정 · 삭제" hidden>
				<section>
					<h2>입력 · 수정 · 삭제</h2>
					<ul>
						<li><b>입력</b> 단추 · 행의 <b>수정</b> 단추 · 체크한 행의 <b>삭제</b> 단추(단추 이름은 쿼리 이름)는 레이어로 열립니다. 실패하면 레이어 안에 사유가 보입니다.</li>
						<li>입력칸이 비어 있을 때 흐린 예시 글자(placeholder)가 보이고, 라벨 옆 ⓘ 에 마우스를 올리면 도움말이 보입니다.</li>
						<li>수정 · 삭제는 목록을 연 뒤 다른 사람이 그 행을 바꿨으면 거부됩니다. 목록을 다시 열고 하세요.</li>
						@if(setup)
						<li>입력 · 수정 · 삭제한 기록은 메뉴 관리의 <a class="link link-hover" href="#history">변경 이력</a>(데이터 변경)에 남고, 수정 · 삭제는 거기서 되돌릴 수 있습니다.</li>
						@endif
						@if(setup)
						<li>체크한 행을 다른 망으로 보내는 <b>○○망으로 내보내기</b>는 <a class="link link-hover" href="#netcopy">망복사</a>를 보세요.</li>
						@endif
					</ul>
				</section>
			</div>

			<div id="use-excel" role="tabpanel" aria-label="엑셀" hidden>
				<section>
					<h2>엑셀 내려받기</h2>
					<p>지금 검색 조건 · 정렬 그대로 내려받습니다(메뉴 관리에서 켠 메뉴만). 첫 줄은 목록 열 제목입니다.</p>
				</section>
				<section>
					<h2>엑셀로 입력</h2>
					<p><b>엑셀로 (입력 쿼리 이름)</b> 단추로 여러 행을 한 번에 넣습니다. 양식을 내려받아 둘째 줄부터 채워 올립니다. 틀린 행이 하나라도 있으면 아무것도 넣지 않고 행 번호 · 사유를 보입니다.</p>
					<ul>
						<li>칸 이름(첫 줄)은 양식 제목 · 목록 제목(조회 쿼리 별칭) · 파라미터 이름 중 무엇이든 됩니다. 목록 엑셀을 내려받아 고친 뒤 그대로 올려도 됩니다(목록에만 있는 번호 · 등록일 같은 칸은 무시).</li>
						<li>양식에도 목록에도 없는 칸 이름(오타 · 고친 제목)이 있으면 아무것도 넣지 않고 그 이름을 보입니다.</li>
						<li>목록에서 숨긴 칸도 입력 쿼리에 있으면 양식에 나오고 받습니다.</li>
						<li>빈 칸은 입력 쿼리의 기본값으로, 기본값도 없는데 필수면 그 행이 막힙니다. 한 번에 최대 1,000행입니다.</li>
					</ul>
				</section>
			</div>
		</div>
	</div>
</div>

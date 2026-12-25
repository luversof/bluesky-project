-- PoB 헤드리스 상주 워커.
-- HeadlessWrapper 를 한 번만 로드하고, stdin 으로 빌드 XML 을 계속 받아 계산 결과를 stdout 으로 돌려준다.
-- 이렇게 하면 eval 마다 luajit 프로세스 + PoB 데이터 로드를 반복하지 않아 크게 빨라진다.
--
-- 프로토콜(한 요청):
--   stdin  : XML 여러 줄 … 그리고 마지막에 "@@END@@" 한 줄
--   stdout : 성공 "@@POB_RESULT@@{json}" / 실패 "@@POB_ERROR@@메시지" (그 외 stdout 은 PoB 로그)
-- stdin EOF 면 종료.
-- 사용법: (cwd = <pob-src>/src) luajit <이경로>/worker.lua
-- ⚠ 남의 빌드는 싣지 않는다 — 장비 · 주얼이 다 찬 빌드를 여러 개 실으면 앞 빌드가 뒤 빌드 값에 번진다(PoE2 실빌드 60개 중 19개가 0.1~5% 달라짐,
--   같은 빌드를 새 워커에 실으면 일회용과 같다 — 12-25 실측). 그런 빌드는 calc.lua 로 잰다.

local pob = dofile((arg[0]:match("^.*[/\\]") or "") .. "common.lua")

-- 이 워커의 Lua 상태를 더 믿을 수 없는 상황 — 상주 워커는 빌드를 여러 번 실어 나면 PoB 내부 상태가
-- 무너져 스펙 임포트가 조용히 실패한다(실측: 동일 XML 이 새 워커에선 성공, 상주 워커에선 클래스 3→0).
-- 빌드 문제가 아니라 워커 문제니 스스로 죽어 Java 가 새 워커로 재시도하게 한다.
local function fatal(msg)
	io.write("@@POB_FATAL@@" .. msg .. "\n")
	io.flush()
	os.exit(1)
end

-- 준비 완료 신호 (Java 가 워커 기동 확인)
io.write("@@POB_READY@@\n")
io.flush()

while true do
	-- 한 요청의 XML 을 "@@END@@" 마커까지 읽어 모은다
	local lines = {}
	while true do
		local line = io.read("*l")
		if line == nil then
			-- stdin EOF → 종료
			os.exit(0)
		end
		if line == "@@END@@" then break end
		lines[#lines + 1] = line
	end
	local ok, res = pcall(pob.calculate, table.concat(lines, "\n"), fatal)
	io.write((ok and "@@POB_RESULT@@" or "@@POB_ERROR@@") .. tostring(res) .. "\n")
	io.flush()
end

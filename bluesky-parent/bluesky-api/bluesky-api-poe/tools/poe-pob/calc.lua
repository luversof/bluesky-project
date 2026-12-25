-- PoB 헤드리스 계산 러너.
-- 사용법: (cwd = <pob-src>/src 필수) luajit <이경로>/calc.lua <build-xml-파일>
-- 빌드 XML(이미 zlib 해제된 PoB XML)을 로드해 계산 스탯을 JSON 한 줄로 출력한다.
-- 출력 마커: 성공 = "@@POB_RESULT@@{...}", 실패 = "@@POB_ERROR@@메시지" (그 외 stdout 은 PoB 로그)

local xmlPath = ...
if not xmlPath then
	print("@@POB_ERROR@@usage: luajit calc.lua <build-xml>")
	os.exit(1)
end

local ok, err = pcall(function()
	local pob = dofile((arg[0]:match("^.*[/\\]") or "") .. "common.lua")
	local file = assert(io.open(xmlPath, "rb"), "빌드 XML 열기 실패: " .. xmlPath)
	local xmlText = file:read("*a")
	file:close()
	print("@@POB_RESULT@@" .. pob.calculate(xmlText, error))
end)

if not ok then
	print("@@POB_ERROR@@" .. tostring(err))
	os.exit(1)
end

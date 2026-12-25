-- calc.lua(일회용) · worker.lua(상주)가 함께 쓰는 것 — PoB 준비, 빌드 싣기 · 검증, 스탯 추리기.
-- 두 러너가 같은 내용을 따로 적어 두어 스탯 목록이 어긋난 적이 있어(정신력 · 소환수 최대 피격) 한 파일로 모았다(12-25).
-- PoE1(pob-src) · PoE2(pob2-src) 엔진에 똑같이 쓴다. 사용법: (cwd = <pob-src>/src) local pob = dofile(<이경로>/common.lua)
-- PoB 순수 Lua 모듈(base64/sha1/xml/dkjson)은 runtime/lua, 바이너리 모듈(lua-utf8 등)은 runtime 에 들어있다
package.path = package.path .. ";../runtime/lua/?.lua;../runtime/lua/?/init.lua"
package.cpath = package.cpath .. ";../runtime/?.dll"

dofile("HeadlessWrapper.lua")

-- PoB 의 HeadlessWrapper 는 Inflate/NewFileSearch 가 **빈 스텁**이라(원본 주석: "TODO: And this")
-- 무궁한(타임리스) 주얼 데이터(Data/TimelessJewelData/*.zip)를 아예 못 읽는다 → 반경 변환이 계산되지 않는다.
-- 우리는 파이프라인에서 .zip 을 미리 풀어 **.bin** 을 만들어 두고, 여기서 NewFileSearch 만 최소 구현해
-- PoB 가 "압축 해제본이 최신" 경로를 타도록 한다(Inflate 없이 동작).
-- GetScriptPath() 스텁이 "" 라서 PoB 가 "/Data/TimelessJewelData/…" 를 **드라이브 루트** 기준으로 연다 → 항상 실패.
-- cwd(= pob-src/src) 를 돌려주면 상대 경로가 제대로 풀린다.
function GetScriptPath()
	return "."
end
local function fileExists(path)
	local f = io.open(path, "rb")
	if f then f:close() return true end
	return false
end
local rawNewFileSearch = NewFileSearch
function NewFileSearch(pattern, ...)
	if type(pattern) == "string" and pattern:find("TimelessJewelData") and not pattern:find("%*") then
		if not fileExists(pattern) then return nil end
		-- .bin 을 항상 "더 최신"으로 보고해 압축 해제본 경로를 태운다
		local modified = pattern:sub(-4) == ".bin" and 2 or 1
		local name = pattern:match("[^/]+$") or pattern
		return {
			GetFileName = function() return name end,
			GetFileModifiedTime = function() return modified end,
			GetFileSize = function() return 0 end,
			NextFile = function() return false end,
		}
	end
	if rawNewFileSearch then return rawNewFileSearch(pattern, ...) end
	return nil
end
-- Abyss 타임리스 주얼(아마나무 · 쿠르갈 · 테크로드 · 울라만 · 조라스)은 PoB 가 .bin 캐시 없이(cacheUncompressed=false) 늘
-- 분할 zip 을 이어 Inflate 로 푼다 → 헤드리스 빈 스텁이라 "Invalid Abyss timeless jewel header" 로 스펙 임포트가 실패했다
-- (10-05 C166, 엔진 단계 10건). 파이프라인(timeless-bin.mjs)이 미리 푼 .bin 을 압축본 크기로 짝지어 돌려준다(이름이 인자로 안 온다).
local rawInflate = Inflate
local abyssBinBySize = nil
function Inflate(data)
	if type(data) == "string" then
		if not abyssBinBySize then
			abyssBinBySize = {}
			for _, name in ipairs({ "AbyssAmanamu", "AbyssKurgal", "AbyssTecrod", "AbyssUlaman", "AbyssZorath" }) do
				local base = "./Data/TimelessJewelData/" .. name
				local size, part = 0, 0
				while true do
					local f = io.open(base .. ".zip.part" .. part, "rb")
					if not f then break end
					size = size + f:seek("end")
					f:close()
					part = part + 1
				end
				if part == 0 then
					local f = io.open(base .. ".zip", "rb")
					if f then size = f:seek("end") f:close() end
				end
				if size > 0 then abyssBinBySize[size] = base .. ".bin" end
			end
		end
		local bin = abyssBinBySize[#data]
		if bin then
			local f = io.open(bin, "rb")
			if f then
				local out = f:read("*a")
				f:close()
				return out
			end
		end
	end
	if rawInflate then return rawInflate(data) end
	return nil
end

-- ⚠ PoB 는 빌드 로드 중 오류를 자신의 PCall 로 삼킨다. 그러면 스펙 임포트가 중단된 채
-- 기본값(사이온·빈 트리) 빌드가 계산되어 **그럴듯한 가짜 수치**가 나간다(실측: 타임리스 주얼 빌드
-- 16건이 전부 동일한 EHP 9,606). 로드 구간의 오류를 붙잡아 명시적 실패로 바꾼다.
local pobLoadError = nil
local pobCapturing = false
local rawPCall = PCall
function PCall(func, ...)
	local err = rawPCall(func, ...)
	if pobCapturing and type(err) == "string" and not pobLoadError then pobLoadError = err end
	return err
end

local dkjson = require("dkjson")

-- 표시/랭킹/최적화에 쓰는 핵심 스탯만 추린다 (없는 키는 그대로 생략됨)
local KEYS = {
	"CombinedDPS", "TotalDPS", "FullDPS", "AverageDamage", "Speed",
	"Life", "LifeUnreserved", "EnergyShield", "Mana", "Ward",
	-- PoE2(PoB-PoE2 엔진 공용) — 정신력. PoE1 엔 없는 키라 그쪽 결과엔 생략된다
	"Spirit", "SpiritUnreserved",
	-- 속성: 장비 요구치(힘/민첩/지능) 충족 여부 판정에 쓴다
	"Str", "Dex", "Int",
	-- 총 요구 속성(장비+젬 합산, PoB 집계) — 젬 요구치까지 포함한 실현 가능성 판정에 쓴다
	"ReqStr", "ReqDex", "ReqInt",
	-- 명중/명중률 — 공격 빌드의 DPS 는 명중 가정에 크게 좌우된다(표준 무기 +2000 전제)
	"Accuracy", "AccuracyHitChance",
	"Armour", "Evasion", "TotalEHP",
	-- 생명 재생/순재생 — 정의의 화염류(자가연소) 지속력 판정용. NetLifeRegen<=0 이면 제 불에 타 죽는 빌드.
	"LifeRegen", "LifeRegenRecovery", "NetLifeRegen",
	"ManaReserved", "ManaReservedPercent", "ManaUnreserved", "ManaUnreservedPercent",
	"LifeReserved", "LifeReservedPercent",
	"FireResist", "ColdResist", "LightningResist", "ChaosResist",
	-- 실효 캡 대비 미달/초과 — 캡(최대 저항) 자체가 병목인지(치프틴 RF 화염 86 정체 수사) 판별용.
	-- Missing = max(0, 캡-현재), OverCap = max(0, 총량-캡). Missing>0 이면 총량 부족, =0 인데 목표 미달이면 캡 부족.
	"MissingFireResist", "MissingColdResist", "MissingLightningResist",
	"FireResistOverCap", "ColdResistOverCap", "LightningResistOverCap",
	-- 방어 레이어(현 패치 핵심): 주문 억제/막기/주문 막기 — PoB 스탯시트 파리티
	"SpellSuppressionChance", "BlockChance", "SpellBlockChance",
	"CritChance", "CritMultiplier", "EffectiveMovementSpeedMod",
	-- 유형별 최대 피격 생존(단일 히트) — 방어 관점 가정 시뮬레이션
	"PhysicalMaximumHitTaken", "FireMaximumHitTaken", "ColdMaximumHitTaken",
	"LightningMaximumHitTaken", "ChaosMaximumHitTaken",
}

-- 미니언 빌드: 플레이어가 직접 안 때려 player output 의 DPS 는 0 이고 실제 피해는 미니언 output 에 있다.
-- DPS 키만 미니언 값으로 폴백(방어/생명 등은 플레이어 값 유지). 경로 전부 nil-guard → 미니언 없으면 무효(안전).
local MINION_DPS_KEYS = { CombinedDPS = true, TotalDPS = true, AverageDamage = true, FullDPS = true, FullDotDPS = true }

local function mainSkill()
	local env = build.calcsTab.mainEnv
	return env and env.player and env.player.mainSkill
end

local function minionOutput()
	local ms = mainSkill()
	return ms and ms.minion and ms.minion.output or nil
end

local function finite(value)
	return type(value) == "number" and value == value and value ~= math.huge and value ~= -math.huge
end

local function stat(key, output, minionOut)
	local value = output[key]
	-- DPS 키가 0/부재이고 미니언 output 에 값이 있으면 미니언 값 사용
	if minionOut and MINION_DPS_KEYS[key] and (not value or value == 0) and type(minionOut[key]) == "number" then
		value = minionOut[key]
	end
	return finite(value) and value or nil
end

-- 다시 계산 — PoB 화면은 계산 전에 늘 캐시를 비운다(Build:OnFrame). 안 비우면 발동 스킬이 바꾸기 전 발동 속도 · 비용을 그대로 쓴다
local function rebuild()
	wipeGlobalCache()
	build.calcsTab:BuildOutput()
end

-- PoE2 스킬은 부분(statSet)과 딸린 스킬로 나뉘고 첫 부분이 피해를 안 주는 것이 있다 — 구르기 강타(구르기 · 1차 · 2차 강타), 공성
--   발리스타(발리스타 · 볼트 · 폭발). PoB 화면처럼 첫 부분만 재면 때리는 스킬이 0 이 된다. 첫 부분이 0 이면 가장 센 부분을 골라
--   다시 계산하고 그 이름을 돌려준다. 소환수는 기술을 앞에서부터 보아 처음으로 피해를 주는 것(수확자: 먹어치우기 → 기본 공격) —
--   가장 센 것을 고르면 재사용이 긴 궁극기가 부풀려진다. 우리가 만든 기준 캐릭터(<Build bestPart="true">)에만 한다 — 남의 빌드는 고른 그대로 잰다.
local function pickBestPart()
	local function dps() return stat("CombinedDPS", build.calcsTab.mainOutput or {}, minionOutput()) or 0 end
	local group = build.skillsTab.socketGroupList[build.mainSocketGroup or 1]
	if not group then return nil end
	local best = nil
	local function minionSkills()
		local minion = mainSkill() and mainSkill().minion
		return minion and minion.activeSkillList and #minion.activeSkillList or 0
	end
	local function select(skillIndex, setIndex, minionIndex)
		group.mainActiveSkill = skillIndex
		rebuild()
		local effect = mainSkill() and mainSkill().activeEffect
		local granted, src = effect and effect.grantedEffect, effect and effect.srcInstance
		if granted and src and src.statSet and (src.statSet[granted.id] or 1) ~= setIndex then
			src.statSet[granted.id] = setIndex
			rebuild()
		end
		if src and minionSkills() > 1 and (src.skillMinionSkill or 1) ~= minionIndex then
			src.skillMinionSkill = minionIndex
			rebuild()
		end
		return granted
	end
	for skillIndex = 1, math.max(1, #(group.displaySkillList or {})) do
		local granted = select(skillIndex, 1, 1)
		for setIndex = 1, granted and granted.statSets and #granted.statSets or 1 do
			if setIndex > 1 then select(skillIndex, setIndex, 1) end
			local value, minionIndex = dps(), 1
			while value == 0 and minionIndex < minionSkills() do
				minionIndex = minionIndex + 1
				select(skillIndex, setIndex, minionIndex)
				value = dps()
			end
			local set = granted and granted.statSets and granted.statSets[setIndex]
			local label = set and set.label or granted and granted.name
			if minionIndex > 1 then label = mainSkill().minion.mainSkill.activeEffect.grantedEffect.name end
			-- 이름 없는 부분은 무엇을 잰 값인지 말할 수 없어 고르지 않는다(그림자 환영)
			if label and label ~= "" and value > 0 and (not best or value > best.value) then
				best = { value = value, skill = skillIndex, set = setIndex, minion = minionIndex, label = label }
			end
		end
	end
	if best then
		select(best.skill, best.set, best.minion)
		if dps() == best.value then return best.label end
	end
	return nil
end

-- 지금 계산된 빌드의 스탯
local function collect()
	local result = {}
	local output = build.calcsTab.mainOutput or {}
	local minionOut = minionOutput()
	for _, key in ipairs(KEYS) do result[key] = stat(key, output, minionOut) end
	-- PoE2: 실제로 잰 무기 세트 — 주 스킬을 켜진 세트에서 못 쓰면 PoB 가 말없이 다른 세트로 잰다
	result.WeaponSet = build.calcsTab.mainEnv and build.calcsTab.mainEnv.weaponSet

	-- 소환수 생존 — 주 스킬 소환수의 방어(PoB 가 calcs.defence + buildDefenceEstimations 로 소환수에게도 계산한다).
	--   "Minion" 접두 키로 따로 싣는다(플레이어 값과 섞지 않는다). 발단(2026-09-29): 업그레이드 가이드가 수호자 빌드의
	--   소환수 생명력 보조를 "DPS 기여 0%" 로 보고 교체를 권했다 — 플레이어 EHP 만 봐서 소환수가 버티는 몫이 안 보였다.
	--   최적화기의 균형 목표도 소환수 EHP 를 생존에 곱한다(10-05 C168).
	if minionOut then
		for _, key in ipairs({ "Life", "EnergyShield", "TotalEHP", "PhysicalMaximumHitTaken", "FireMaximumHitTaken",
				"ColdMaximumHitTaken", "LightningMaximumHitTaken", "ChaosMaximumHitTaken" }) do
			if finite(minionOut[key]) then result["Minion" .. key] = minionOut[key] end
		end
	end

	-- 인게임에서 **실제로는 적용되지 않는** 보조젬 수 — 판정은 PoB 자신의 함수를 그대로 쓴다
	--   (규칙이 소환수 타입·아이템 부여·imbued 까지 얽혀 있어 재구현하면 틀린다).
	--   발단(2026-09-09): 유령 소환 빌드가 Hextoad(requireSkillTypes = Hex+AppliesCurse)를 물고 있었다.
	--   PoB 는 그걸 보조로 **적용하지 않으면서도** Bursting Toad 를 만들어 축 피해의 99.5% 를 냈다
	--   (12,599,280 / 12,660,045). 인게임에선 소켓만 낭비하는 조합이라 최적화기가 고르면 안 된다.
	do
		local env2 = build.calcsTab.mainEnv
		local ms2 = env2 and env2.player and env2.player.mainSkill
		local group2 = build.skillsTab.socketGroupList
			and build.skillsTab.socketGroupList[build.mainSocketGroup or 1]
		if ms2 and group2 and calcLib and calcLib.canGrantedEffectSupportActiveSkill then
			-- 보조 젬 하나가 효과를 여럿 준다(집중 유지 중 시전 = 유지하는 쪽 · 발동되는 쪽) — 하나라도 맞으면 적용된 것이다
			local function supports(gi, skill)
				for _, ge in ipairs(gi.gemData.grantedEffectList or { gi.gemData.grantedEffect }) do
					if ge.support and calcLib.canGrantedEffectSupportActiveSkill(ge, skill) then return true end
				end
				return false
			end
			local count, unapplied = 0, {}
			for _, gi in ipairs(group2.gemList or {}) do
				local ge = gi.gemData and gi.gemData.grantedEffect
				if ge and ge.support and gi.enabled ~= false and not supports(gi, ms2) then
					count = count + 1
					-- 이름은 같은 묶음의 어느 스킬도 돕지 않는 것만 — 다른 스킬을 도우면 칸만 차지하는 게 아니다
					local idle = true
					for _, other in ipairs(env2.player.activeSkillList or {}) do
						if other.socketGroup == group2 and supports(gi, other) then idle = false end
					end
					if idle then table.insert(unapplied, gi.nameSpec or ge.name) end
				end
			end
			result.UnappliedSupportCount = count
			result.UnappliedSupports = unapplied[1] and unapplied -- 이름(화면용)
		end
	end

	-- 실제로 잰 주 스킬이 그룹의 몇 번째 젬인지. PoB 의 mainActiveSkill 은 젬이 아니라 "젬이 주는 스킬" 번호라(바알 젬은 둘을 준다) XML 만
	--   보고는 못 센다. MainSkillSecond = 그 젬의 딸린 스킬을 쟀다(바알 젬의 보통 스킬)
	do
		local effect = mainSkill() and mainSkill().activeEffect
		local group3 = build.skillsTab.socketGroupList[build.mainSocketGroup or 1]
		for index, gi in ipairs(effect and effect.srcInstance and group3 and group3.gemList or {}) do
			if gi == effect.srcInstance then
				result.MainSkillGem = index
				result.MainSkillSecond = gi.gemData and effect.grantedEffect ~= gi.gemData.grantedEffect and 1 or 0
			end
		end
	end

	-- 자원이 모자라 **인게임에선 못 쓰는** 스킬 — PoB 는 사이드바 경고("You do not have enough Mana to use: …")만 띄우고
	--   계산은 그대로 해서 수치만 보면 멀쩡해 보인다(Calcs.lua 의 *CostWarning / *CostWarningList).
	--   MainSkillCostWarning = 주 스킬이 비용을 못 치름(1/0), CostWarningCount = 비용을 못 치르는 스킬 수(주 스킬 포함).
	--   발단(2026-09-29): 업그레이드 가이드가 실빌드(족장)의 생명력 전환을 잔혹으로 바꾸라고 했다(DPS +17%) —
	--   마나를 오라에 묶어 둔 빌드면 그 교체로 주 스킬을 못 쓴다. 최적화기 비용 게이트도 이 값을 쓴다(10-13 C307).
	do
		local mainWarn = 0
		-- 어느 자원이 모자란지(10-13 C307): 마나 1 · 생명력 2 · 보호막 4 · 분노 8 · 룬 보호막 16(PoE2) — 최적화기는 예약(오라)과 얽힌 마나 · 생명력 · 보호막만 고친다
		local mask = 0
		for key, bit in pairs({ ManaCostWarning = 1, LifeCostWarning = 2, ESCostWarning = 4, RageCostWarning = 8, WardCostWarning = 16 }) do
			if output[key] == true then mainWarn = 1; mask = mask + bit end
		end
		local count, names, seen = 0, {}, {}
		for _, key in ipairs({ "LifeCostWarningList", "ManaCostWarningList", "RageCostWarningList", "ESCostWarningList", "WardCostWarningList",
				"LifePercentCostPercentCostWarningList", "ManaPercentCostPercentCostWarningList" }) do
			for _, name in ipairs(type(output[key]) == "table" and output[key] or {}) do
				count = count + 1
				if not seen[name] then seen[name] = true; table.insert(names, name) end
			end
		end
		result.MainSkillCostWarning = mainWarn
		result.MainSkillCostWarningMask = mask
		result.CostWarningCount = count
		result.CostWarningSkills = names[1] and names -- 이름(화면용, 두 자원이 모자라도 한 번)
	end
	return result
end

local pob = {}

-- 빌드 XML 을 싣고 스탯 JSON 을 돌려준다. fatal(메시지) = 빌드가 아니라 엔진 상태를 믿을 수 없을 때 부를 함수(돌아오지 않는다).
function pob.calculate(xml, fatal)
	local function fail(msg) fatal(msg .. (pobLoadError and (": " .. pobLoadError) or "")) end
	pobLoadError = nil
	pobCapturing = true
	wipeGlobalCache() -- 상주 워커: 앞 빌드의 발동 속도 · 비용이 이 빌드로 새지 않게(PoE2 는 읽을 때 안 비운다)
	loadBuildFromXML(xml)
	pobCapturing = false
	-- 로드 검증: 스펙 임포트가 조용히 실패하면 PoB 는 예외 없이 기본값 빌드를 계산해 **가짜 수치**를 낸다
	-- (실측: 타임리스 주얼 빌드 16건이 마라우더 → 사이온으로 떨어져 전부 동일한 EHP 9,606).
	-- XML 의 classId 와 실제 로드된 클래스를 대조해 어긋나면 명시적 실패로 바꾼다.
	local wantClass = tonumber(xml:match('<Spec[^>]-%sclassId="(%d+)"'))
	local gotClass = build.spec and build.spec.curClassId
	if wantClass and gotClass and wantClass ~= gotClass then
		fail("스펙 임포트 실패(클래스 " .. wantClass .. " → " .. gotClass .. ")")
	end
	-- ⚠ 여기서 runCallback("OnFrame") 로 계산을 재촉하면 안 된다 — OnFrame 은 UI 작업(Build.lua 로드아웃 목록)을
	-- 거쳐 헤드리스에서 오류를 내고 상주 워커의 treeTab 을 손상시킨다(다음 요청부터 specList 가 비어 스펙 임포트 실패).
	if not build.calcsTab.mainOutput or next(build.calcsTab.mainOutput) == nil then
		fail("계산 결과 없음(mainOutput 비어 있음)")
	end
	local result = collect()
	if (result.CombinedDPS or 0) == 0 and xml:find('<Build[^>]-%sbestPart="true"') then
		local part = pickBestPart()
		-- 고를 부분이 없으면 처음 잰 결과를 그대로 쓴다
		if part then
			result = collect()
			result.Part = part
		end
	end
	-- ⚠ dkjson 은 빈 Lua 테이블을 **배열 []** 로 인코딩한다 → Java 쪽 Map 역직렬화가
	-- "Cannot deserialize LinkedHashMap from Array" 로 터져 진짜 원인이 가려진다(타임리스 주얼에서 발각).
	return next(result) == nil and "{}" or dkjson.encode(result)
end

return pob

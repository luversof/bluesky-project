// 배당 수익률 표에서 행을 골랐을 때 나오는 '선택 합계'가 서버 합계행과 같은 규칙으로 계산되는지 본다.
//
// 두 수익률의 분자는 같아야 한다 - 기준일 원금이 있는 배당의 세후액(netWithPrincipalCost)만 쓴다.
// 기준일에 원금이 없던 배당(지급일 전에 전량 매도한 건)은 분모(일수 합계·기준일 평균원금)에 기여하지
// 않으므로, 분자에만 넣으면 수익률이 과대 계상된다. 서버(YieldAccumulator.toView)는 세 수익률 모두
// 그렇게 계산한다.
//
// 실측 2026-08-24: 브라우저 쪽은 일평균원금 기준 수익률만 totalNetAmount(전부)를 쓰고 있었다.
//  - 전체를 고르면 분자가 서버 합계행보다 0.235% 컸다(그 차이가 곧 걸러져야 할 5 건이다).
//  - 배당이 그 5 건뿐인 종목을 하나만 고르면 더 크게 어긋났다 - NAVER 는 배당이 1 건
//    뿐이고 2021-01-18 에 전량 매도한 뒤 2021-04-08 에 지급됐다. 서버 행은 0.00% 인데 선택 합계는
//    0 이 아닌 값을 냈다.
//
// 2026-09-28: 선택 합계의 수익률은 표의 기본 열과 같은 "연 수익률" 이다 - 세후 배당(원금 있는 것) x 365 / 원금 x 일 합(principalCostDaySum).
// 분자 규칙(걸러진 세후액)은 그대로다. 아래 예시의 원금 x 일 합은 "평균 원금 x 365 일" 로 잡아 예전 기대값(8% · 4%)이 그대로 성립한다.
//
// 문자열을 찾는 대신 JTE 에 박힌 함수를 그대로 꺼내 가짜 DOM 위에서 돌린다 - 식을 바꿔 적어도
// 결과로 잡힌다.
import assert from "node:assert/strict";
import test from "node:test";
import { readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

globalThis.window = globalThis;
globalThis.appLocale = () => "en-US";
await import("../../resources/static/js/stock/rowSelection.js");

const MAIN = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
// 2026-09-08 인라인 스크립트가 /js/stock/dividendHistory.ts 로 옮겨갔다. 빌드 산출물(식별자 보존)에서 꺼낸다.
const TEMPLATE = join(MAIN, "resources/static/js/stock/dividendHistory.js");
const FUNCTION_NAME = "updateDividendYieldSelectionSummary";

/** 이름 붙은 함수 하나를 중괄호 짝을 맞춰 잘라 낸다. */
function extractFunction(source, name) {
	const start = source.indexOf("function " + name);
	assert.ok(start > 0, name + " 을 템플릿에서 찾지 못했다 - 검사가 무력해진다");
	let at = source.indexOf("{", start);
	let depth = 1;
	while (depth > 0) {
		at++;
		const c = source[at];
		if (c === undefined) throw new Error(name + " 의 중괄호 짝이 맞지 않는다");
		if (c === "{") depth++;
		else if (c === "}") depth--;
	}
	return source.slice(start, at + 1);
}

/** 선택 합계가 화면에 쓴 값을 담는다. */
function fakeSection(rows, summaryDataset) {
	const written = {};
	const labelFor = (key) => ({
		set textContent(value) {
			written[key] = value;
		},
		classList: { toggle() {} },
	});
	const summary = {
		dataset: summaryDataset,
		classList: { toggle() {} },
		closest: () => null,
		querySelector(selector) {
			const key = /\[data-dividend-yield-selection-([a-z-]+)\]/.exec(selector);
			return key ? labelFor(key[1]) : null;
		},
	};
	const table = {
		tBodies: [
			{
				querySelectorAll: () =>
					rows.map((dataset) => ({ dataset })),
			},
		],
	};
	return {
		written,
		section: {
			querySelector(selector) {
				if (selector.includes("selection-summary")) return summary;
				if (selector.includes("selection-table")) return table;
				return null;
			},
		},
	};
}

function runSummary(rows, summaryDataset) {
	const body = extractFunction(readFileSync(TEMPLATE, "utf8"), FUNCTION_NAME);
	const sandbox = {
		formatNumber: (value) => String(value),
		formatFixedNumber: (value, digits) => Number(value).toFixed(digits),
		// 선택 건수 문구의 단수/복수 고르기(common.js 의 applyCountChoice 를 감싼 것) - 이 시험은 수익률만 보므로 문구 그대로.
		countChoice: (pattern) => pattern,
		win: globalThis,
	};
	vm.createContext(sandbox);
	vm.runInContext(body + ";this.__run = " + FUNCTION_NAME + ";", sandbox);
	const fake = fakeSection(rows, summaryDataset);
	sandbox.__run(fake.section);
	return fake.written;
}

const SUMMARY_DATASET = {
	totalNetAmount: "1000",
	countTemplate: "{0}",
	weightLabel: "비중",
	basisLabel: "기준",
};

test("일평균원금 기준 수익률은 기준일 원금이 있는 배당만 분자에 넣는다", () => {
	// 원금이 있는 행(세후 800, 일수평균원금 10,000)과 원금이 없던 행(세후 200)을 함께 고른다.
	const written = runSummary(
		[
			{
				grossAmount: "900",
				netAmount: "800",
				taxAmount: "100",
				taxableAmount: "900",
				averageDailyPrincipalCost: "10000",
				averagePrincipalCost: "10000",
				netWithPrincipalCost: "800",
				principalCostDaySum: "3650000",
			},
			{
				grossAmount: "220",
				netAmount: "200",
				taxAmount: "20",
				taxableAmount: "220",
				averageDailyPrincipalCost: "0",
				averagePrincipalCost: "0",
				netWithPrincipalCost: "0",
				principalCostDaySum: "0",
			},
		],
		SUMMARY_DATASET,
	);

	// 분자 800 x 365 / 원금 x 일 3,650,000 = 8.00%. 전부(1,000)를 넣으면 10.00% 가 된다.
	assert.equal(written.yield, "8.00%");
	// 세후 합계 자체는 고른 행 전부를 더한다(수익률 분자와 다른 값이다).
	assert.equal(written.net, "1000");
	assert.equal(written["daily-capital"], "10000");
});

test("기준일 원금이 없던 배당만 고르면 수익률이 0 이다", () => {
	// 실측 사례(NAVER): 배당 1 건, 전량 매도 뒤 지급이라 분모에 기여하지 않는다.
	// 일수 합계에는 보유 기간이 있어 분모가 0 이 아니다 - 분자만 0 이어야 한다.
	const written = runSummary(
		[
			{
				grossAmount: "120000",
				netAmount: "101520",
				taxAmount: "18480",
				taxableAmount: "120000",
				averageDailyPrincipalCost: "5000000",
				averagePrincipalCost: "0",
				netWithPrincipalCost: "0",
				principalCostDaySum: "1825000000",
			},
		],
		SUMMARY_DATASET,
	);

	assert.equal(written.yield, "0.00%", "서버 합계행은 0.00% 인데 선택 합계만 다른 값을 내면 안 된다");
	assert.equal(written["basis-yield"], "기준 0.00%");
});

test("두 수익률이 같은 분자를 쓴다", () => {
	// 원금이 있는 행만 고르면 분자가 같으므로, 분모가 같을 때 두 수익률도 같아야 한다.
	const written = runSummary(
		[
			{
				grossAmount: "900",
				netAmount: "800",
				taxAmount: "100",
				taxableAmount: "900",
				averageDailyPrincipalCost: "20000",
				averagePrincipalCost: "20000",
				netWithPrincipalCost: "800",
				principalCostDaySum: "7300000",
			},
		],
		SUMMARY_DATASET,
	);

	assert.equal(written.yield, "4.00%");
	assert.equal(written["basis-yield"], "기준 4.00%");
});

test("연 수익률은 원금 x 일 합으로 1 년 기준을 낸다 - 기간 일평균 투입원금은 쓰지 않는다", () => {
	// 30 일 동안 10 만 원을 들고 세후 100 원: 100 x 365 / 3,000,000 = 1.2167%.
	// 기간 일평균 투입원금(예전 분모)은 일부러 엉뚱한 값(1)을 둔다 - 그것으로 나누면 10,000% 가 나온다.
	const written = runSummary(
		[
			{
				grossAmount: "100",
				netAmount: "100",
				taxAmount: "0",
				taxableAmount: "0",
				averageDailyPrincipalCost: "1",
				averagePrincipalCost: "100000",
				netWithPrincipalCost: "100",
				principalCostDaySum: "3000000",
			},
		],
		SUMMARY_DATASET,
	);

	assert.equal(written.yield, "1.22%");
});

test("손익 세 칸은 표와 같이 부호를 붙인다", () => {
	const written = runSummary(
		[{ evaluationProfit: "1200", realizedProfit: "0", combinedProfit: "-3400" }],
		SUMMARY_DATASET,
	);
	assert.equal(written["evaluation-profit"], "+1,200");
	assert.equal(written["realized-profit"], "0");
	assert.equal(written["combined-profit"], "-3,400");
});

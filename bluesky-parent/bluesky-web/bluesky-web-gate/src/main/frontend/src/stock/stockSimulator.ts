// @ts-nocheck

// 인출 시뮬레이션 본체. 화면(DOM)과 떼어 두어 브라우저 없이 검증할 수 있게 한다.
// 이 파일 전체가 IIFE 라 안쪽 함수는 내보낼 수 없어서, 계산만 모듈 최상위로 올렸다.
// 동작은 그대로다 - 아래 buildSimulationMap() 이 시나리오마다 simulateScenario() 를 부른다.
// 여섯 함수 모두 인자만 쓰고 DOM/바깥 상태를 건드리지 않는다(옮기기 전에 확인).

const MONTHS_PER_YEAR = 12;

function annualRateToMonthlyRate(annualRate) {
	const numericAnnualRate = Number(annualRate);
	if (!Number.isFinite(numericAnnualRate)) {
		return 0;
	}
	if (numericAnnualRate <= -1) {
		return -1;
	}

	return Math.pow(1 + numericAnnualRate, 1 / MONTHS_PER_YEAR) - 1;
}

function calculateMonthlyDividend(state) {
	return (state.shares * state.annualDividendPerShare) / MONTHS_PER_YEAR;
}

function settleCashFlow({
	sharePrice,
	shares,
	cashReserve,
	reinvestDividends,
}) {
	let nextShares = shares;
	let nextCashReserve = cashReserve;
	let soldSharesForSpending = 0;

	if (nextCashReserve < 0 && sharePrice > 0 && nextShares > 0) {
		const requiredCash = -nextCashReserve;
		soldSharesForSpending = Math.min(
			nextShares,
			Math.ceil(requiredCash / sharePrice),
		);
		nextShares -= soldSharesForSpending;
		nextCashReserve += soldSharesForSpending * sharePrice;
	}

	let reinvestedShares = 0;
	if (reinvestDividends && nextCashReserve > 0 && sharePrice > 0) {
		reinvestedShares = Math.floor(nextCashReserve / sharePrice);
		nextShares += reinvestedShares;
		nextCashReserve -= reinvestedShares * sharePrice;
	}

	return {
		shares: nextShares,
		cashReserve: nextCashReserve,
		soldSharesForSpending,
		reinvestedShares,
	};
}

function createSimulationState(scenario, principal) {
	const sharePrice = scenario.currentPrice;
	const shares = sharePrice > 0 ? Math.floor(principal / sharePrice) : 0;
	const cashReserve = principal - shares * sharePrice;
	const dividendYieldRate = scenario.dividendYieldPct / 100;
	return {
		sharePrice,
		shares,
		// 배당수익률은 "첫 해 주당 배당금"의 초기값을 정하는 용도로만 쓴다.
		// 이후 주당 배당금은 배당성장률로 성장하며, 주가와 무관하다.
		annualDividendPerShare: sharePrice * dividendYieldRate,
		annualSpending: scenario.annualSpending,
		cumulativeDividends: 0,
		cashReserve,
	};
}

function buildInitialSimulationRecord(principal, state) {
	return {
		year: 0,
		sharePrice: state.sharePrice,
		shares: state.shares,
		soldSharesForSpending: 0,
		reinvestedShares: 0,
		annualDividend: 0,
		annualSpending: 0,
		annualGap: 0,
		spendingCoveragePct: null,
		netDividendAfterSpending: 0,
		cumulativeDividends: 0,
		cashReserve: state.cashReserve,
		marketValue: state.shares * state.sharePrice,
		totalWealth: state.shares * state.sharePrice + state.cashReserve,
		principalReturnPct: 0,
		yieldOnCostPct: 0,
		monthlyRecords: [],
	};
}

function simulateYear(
	year,
	state,
	reinvestDividends,
	principal,
	growthRates,
	monthlyRates,
) {
	const plannedAnnualSpending = state.annualSpending;
	const plannedMonthlySpending = plannedAnnualSpending / MONTHS_PER_YEAR;
	let rollingState = {
		sharePrice: state.sharePrice,
		shares: state.shares,
		annualDividendPerShare: state.annualDividendPerShare,
		annualSpending: plannedAnnualSpending,
		cumulativeDividends: state.cumulativeDividends,
		cashReserve: state.cashReserve,
	};
	let annualDividend = 0;
	let annualGap = 0;
	let soldSharesForSpending = 0;
	let reinvestedShares = 0;
	let depleted = false;
	let depletedMonth = null;
	const monthlyRecords = [];

	for (let month = 1; month <= MONTHS_PER_YEAR; month += 1) {
		const monthlyDividend = calculateMonthlyDividend(rollingState);
		const monthlyGap = monthlyDividend - plannedMonthlySpending;
		const sharePrice =
			rollingState.sharePrice * (1 + monthlyRates.priceGrowthRate);
		const settledCashFlow = settleCashFlow({
			sharePrice,
			shares: rollingState.shares,
			cashReserve: rollingState.cashReserve + monthlyGap,
			reinvestDividends,
		});
		const cumulativeDividends =
			rollingState.cumulativeDividends + monthlyDividend;
		const marketValue = settledCashFlow.shares * sharePrice;
		const totalWealth = marketValue + settledCashFlow.cashReserve;
		// 주당 배당금은 주가와 무관하게 배당성장률로만 성장한다.
		const nextAnnualDividendPerShare = Math.max(
			0,
			rollingState.annualDividendPerShare *
				(1 + monthlyRates.dividendGrowthRate),
		);

		annualDividend += monthlyDividend;
		annualGap += monthlyGap;
		soldSharesForSpending += settledCashFlow.soldSharesForSpending;
		reinvestedShares += settledCashFlow.reinvestedShares;
		monthlyRecords.push({
			month,
			sharePrice,
			shares: settledCashFlow.shares,
			monthlyDividend,
			monthlySpending: plannedMonthlySpending,
			monthlyCoveragePct:
				plannedMonthlySpending > 0
					? (monthlyDividend * 100) / plannedMonthlySpending
					: null,
			monthlyGap,
			soldSharesForSpending: settledCashFlow.soldSharesForSpending,
			reinvestedShares: settledCashFlow.reinvestedShares,
			cashReserve: settledCashFlow.cashReserve,
			marketValue,
			totalWealth,
		});

		rollingState = {
			sharePrice,
			shares: settledCashFlow.shares,
			annualDividendPerShare: nextAnnualDividendPerShare,
			annualSpending: plannedAnnualSpending,
			cumulativeDividends,
			cashReserve: settledCashFlow.cashReserve,
		};

		if (!depleted && totalWealth <= 0) {
			depleted = true;
			depletedMonth = month;
		}
	}

	const finalMonth = monthlyRecords.at(-1);
	const cumulativeDividends = rollingState.cumulativeDividends;
	const marketValue = finalMonth ? finalMonth.marketValue : 0;
	const totalWealth = finalMonth ? finalMonth.totalWealth : 0;

	return {
		hadDeficit: annualGap < 0,
		depleted,
		depletedMonth,
		record: {
			year,
			sharePrice: finalMonth ? finalMonth.sharePrice : rollingState.sharePrice,
			shares: finalMonth ? finalMonth.shares : rollingState.shares,
			soldSharesForSpending,
			reinvestedShares,
			annualDividend,
			annualSpending: plannedAnnualSpending,
			annualGap,
			spendingCoveragePct:
				plannedAnnualSpending > 0
					? (annualDividend * 100) / plannedAnnualSpending
					: null,
			netDividendAfterSpending: annualGap,
			cumulativeDividends,
			cashReserve: rollingState.cashReserve,
			marketValue,
			totalWealth,
			principalReturnPct:
				principal > 0 ? ((totalWealth - principal) * 100) / principal : 0,
			yieldOnCostPct: principal > 0 ? (annualDividend * 100) / principal : 0,
			monthlyRecords,
		},
		nextState: {
			sharePrice: rollingState.sharePrice,
			shares: rollingState.shares,
			annualDividendPerShare: rollingState.annualDividendPerShare,
			annualSpending:
				state.annualSpending * (1 + growthRates.annualSpendingGrowthRate),
			cumulativeDividends,
			cashReserve: rollingState.cashReserve,
		},
	};
}

/** 화면에 낼 수 있는 값인지 - 하나라도 유한하지 않으면 그 연차는 통째로 쓸 수 없다. */
function isFiniteRecord(record) {
	return (
		Number.isFinite(record.totalWealth) &&
		Number.isFinite(record.marketValue) &&
		Number.isFinite(record.cashReserve) &&
		Number.isFinite(record.shares) &&
		Number.isFinite(record.sharePrice) &&
		Number.isFinite(record.annualDividend) &&
		Number.isFinite(record.cumulativeDividends)
	);
}

function simulateScenario(scenario) {
	const principal = scenario.principal;
	const growthRates = {
		annualPriceGrowthRate: scenario.annualPriceGrowthPct / 100,
		dividendGrowthRate: scenario.annualDividendGrowthPct / 100,
		annualSpendingGrowthRate: scenario.annualSpendingGrowthPct / 100,
	};
	const monthlyRates = {
		priceGrowthRate: annualRateToMonthlyRate(growthRates.annualPriceGrowthRate),
		dividendGrowthRate: annualRateToMonthlyRate(growthRates.dividendGrowthRate),
	};
	let state = createSimulationState(scenario, principal);
	let firstDeficitYear = null;
	let firstWealthDeclineYear = null;
	let firstShareSaleYear = null;
	let depletionYear = null;
	let depletionMonth = null;
	let overflowYear = null;

	const years = [buildInitialSimulationRecord(principal, state)];

	for (let year = 1; year <= scenario.years; year += 1) {
		const previousRecord = years.at(-1);
		const result = simulateYear(
			year,
			state,
			scenario.reinvestDividends,
			principal,
			growthRates,
			monthlyRates,
		);
		// 배당이 주가와 무관하게 성장하는 모델이라 재투자를 켜고 지출이 없으면 주식 수가 기하급수로
		// 늘어난다. 실측: 지출 0 / 재투자 / 주가성장 0% / 배당성장 10% / 100년이면 90년차에 배정밀도
		// 범위를 넘어 totalWealth 가 Infinity - Infinity = NaN 이 되고, 그 뒤 11개 연차와 최종 자산이
		// 전부 NaN 으로 화면에 나갔다(₩NaN). 표현할 수 없는 연차는 기록하지 않고 거기서 멈춘다.
		if (!isFiniteRecord(result.record)) {
			overflowYear = year;
			break;
		}

		years.push(result.record);
		state = result.nextState;

		if (firstDeficitYear === null && result.hadDeficit) {
			firstDeficitYear = year;
		}
		if (
			firstWealthDeclineYear === null &&
			previousRecord &&
			result.record.totalWealth < previousRecord.totalWealth
		) {
			firstWealthDeclineYear = year;
		}
		if (
			firstShareSaleYear === null &&
			result.record.soldSharesForSpending > 0
		) {
			firstShareSaleYear = year;
		}
		if (depletionYear === null && result.depleted) {
			depletionYear = year;
			depletionMonth = result.depletedMonth;
		}

		if (result.depleted) {
			break;
		}
	}

	const finalYear = years.at(-1);
	// 온전히 버틴 개월 수. 연 단위 지속 기간은 고갈이 일어난 해를 통째로 세므로 최대 11개월을 버린다
	// (실측 2026-08-24: 4년차 1월에 고갈해도 "4년"으로 표시된다). 화면 표기는 그대로 두고, 시나리오
	// 비교에서만 이 값을 1순위로 쓴다 - 연 단위로는 동률이 나서 무관한 기준이 승부를 갈랐다
	// (실측: 고갈 시나리오 3,652개를 짝지은 N쌍 중 N쌍(2.25%)에서 실제로 더 오래 버틴
	//  쪽이 아래로 밀렸다. 예: 65개월 vs 62개월인데 마지막 해 커버리지가 높은 62개월 쪽이 이겼다).
	const sustainableMonths =
		depletionYear !== null
			? (depletionYear - 1) * MONTHS_PER_YEAR + ((depletionMonth || 1) - 1)
			: (overflowYear ? overflowYear - 1 : scenario.years) * MONTHS_PER_YEAR;
	return {
		records: years,
		summary: {
			// 넘쳐서 멈췄으면 실제로 계산해 낸 마지막 해까지만 지속한 것이다(입력한 기간이 아니라).
			sustainableYears:
				depletionYear ||
				(overflowYear ? overflowYear - 1 : scenario.years),
			sustainableMonths,
			firstDeficitYear,
			firstWealthDeclineYear,
			firstShareSaleYear,
			depletionYear,
			depletionMonth,
			overflowYear,
			finalWealth: finalYear.totalWealth,
			finalSpendingCoveragePct: finalYear.spendingCoveragePct,
		},
	};
}

// 이 파일은 type="module" 없이 classic <script src> 로 로드된다. export 문을 넣으면 브라우저가
// "Unexpected token 'export'" 로 파일 전체를 거부해 화면 기능이 통째로 죽는다(실제로 그렇게 깨뜨렸다).
// 그래서 검증용으로는 export 대신 전역에 붙인다 - 브라우저에서는 쓰이지 않고 테스트만 읽는다.
// 그래프에 세로 점선으로 찍을 시나리오 사건(2026-10-28 12차 자율). 요약 카드 · 타임라인 배지에는 "적자 14년 후" 같은 해가 있는데
// 연도별 그래프에는 없어 선이 왜 꺾이는지 짝을 맞춰야 했다. 같은 해의 사건은 한 줄로 묶는다(점선이 겹쳐 글자가 포개진다).
function chartMilestones(
	summary: { firstDeficitYear?: number | null; firstShareSaleYear?: number | null; firstWealthDeclineYear?: number | null; depletionYear?: number | null } | null,
	names: { deficit: string; drawdown: string; decline: string; depleted: string },
): { year: number; text: string }[] {
	if (!summary) return [];
	const events: [number | null | undefined, string][] = [
		[summary.firstDeficitYear, names.deficit],
		[summary.firstShareSaleYear, names.drawdown],
		[summary.firstWealthDeclineYear, names.decline],
		[summary.depletionYear, names.depleted],
	];
	const byYear = new Map<number, string[]>();
	for (const [year, name] of events) {
		if (!year || year <= 0) continue;
		if (!byYear.has(year)) byYear.set(year, []);
		byYear.get(year)!.push(name);
	}
	return [...byYear.entries()].sort((a, b) => a[0] - b[0]).map(([year, list]) => ({ year, text: list.join(" · ") }));
}

// 위 사건을 그리는 Chart.js 플러그인. 차트마다 options.plugins.simMilestones.items 로 받는다. 글자가 가까우면 두 줄로 엇갈린다.
const simMilestonesPlugin = {
	id: "simMilestones",
	afterDatasetsDraw(chart: any, _args: any, options: any) {
		const items: { year: number; text: string }[] = (options && options.items) || [];
		const xScale = chart.scales && chart.scales.x;
		const area = chart.chartArea;
		if (!items.length || !xScale || !area) return;
		const ctx = chart.ctx;
		const labels: any[] = chart.data.labels || [];
		ctx.save();
		ctx.font = "10px sans-serif";
		ctx.textBaseline = "bottom";
		// 줄마다 마지막 글자의 오른쪽 끝 - 빈 줄 중 첫째에 단다(가까운 사건이 셋이면 1 · 3 번째가 한 줄에서 겹쳤다).
		const rowRight: number[] = [];
		for (const item of items) {
			const index = labels.indexOf(item.year);
			if (index < 0) continue;
			const x = xScale.getPixelForValue(index);
			ctx.strokeStyle = "rgba(100,116,139,0.55)";
			ctx.setLineDash([3, 3]);
			ctx.beginPath();
			ctx.moveTo(x, area.top);
			ctx.lineTo(x, area.bottom);
			ctx.stroke();
			ctx.setLineDash([]);
			const width = ctx.measureText(item.text).width;
			const align = x + width / 2 > area.right ? "right" : x - width / 2 < area.left ? "left" : "center";
			const left = align === "right" ? x - width : align === "left" ? x : x - width / 2;
			let row = rowRight.findIndex((right) => right + 6 <= left);
			// shortcut: 위 여백이 두 줄 자리뿐이라 두 줄 다 차 있으면 둘째 줄에 겹친다 - 사건이 넷 이상 몰리면 여백을 늘릴 것.
			if (row < 0) row = Math.min(rowRight.length, 1);
			rowRight[row] = left + width;
			ctx.fillStyle = chart.options.color || "#64748b";
			ctx.textAlign = align;
			ctx.fillText(item.text, x, area.top - 2 - row * 11);
		}
		ctx.restore();
	},
};

(globalThis as any).__stockWithdrawalSimulatorInternals = {
	chartMilestones,
	simulateScenario,
	annualRateToMonthlyRate,
	settleCashFlow,
	MONTHS_PER_YEAR,
};

(() => {
	// 시나리오 비교(어느 시나리오가 나은가)는 화면 밖에서도 검증할 수 있어야 한다 - 이 두 함수는
	// 순수 계산이다. 함수 선언은 호이스팅되므로 아래 조기 반환보다 앞서 붙여도 된다.
	(globalThis as any).__stockWithdrawalSimulatorInternals.buildComparisonValues =
		buildComparisonValues;
	// 화면 표기도 시험한다 - 계산이 맞아도 표기가 거짓말을 할 수 있다.
	// 문구가 아니라 '몇 년' 을 내보낸다(i18n 은 앱 루트가 있을 때만 초기화된다).
	(globalThis as any).__stockWithdrawalSimulatorInternals.sustainablePeriodFacts =
		sustainablePeriodFacts;
	(globalThis as any).__stockWithdrawalSimulatorInternals.compareComparisonEntries =
		compareComparisonEntries;
	(globalThis as any).__stockWithdrawalSimulatorInternals.buildTimelineSegments =
		buildTimelineSegments;

	const root = document.getElementById("stockSimulatorApp");
	if (!root || root.dataset.stockSimulatorInitialized === "true") {
		return;
	}
	root.dataset.stockSimulatorInitialized = "true";

	const STORAGE_KEY = "stock.dividendGrowthSimulator.v1";
	const STORAGE_SCHEMA_VERSION = 3;
	const MAX_SIMULATION_YEARS = 100;
	const MAX_SCENARIOS = 5;
	const COLOR_CLASSES = [
		"bg-primary",
		"bg-secondary",
		"bg-accent",
		"bg-info",
		"bg-success",
	];
	const METRICS = {
		spendingCoveragePct: "spendingCoveragePct",
		annualGap: "annualGap",
		cashReserve: "cashReserve",
		marketValue: "marketValue",
		shareCount: "shares",
		soldSharesForSpending: "soldSharesForSpending",
	};
	const i18nOverrides =
		globalThis.stockSimulatorI18n &&
		typeof globalThis.stockSimulatorI18n === "object"
			? globalThis.stockSimulatorI18n
			: {};

	const i18n = {
		defaultScenarioName: "Base Scenario",
		activeScenario: "Editing",
		localOnly: "localStorage only",
		compareBestChoice: "More Favorable",
		fieldPrincipal: "Principal",
		fieldCurrentPrice: "Price",
		fieldAnnualPriceGrowth: "Price Growth",
		fieldDividendYield: "Dividend Yield",
		fieldAnnualDividendGrowth: "Dividend Growth",
		fieldAnnualSpending: "Spending",
		fieldAnnualSpendingGrowth: "Spending Growth",
		reinvestOn: "Reinvest ON",
		reinvestOff: "Cash Dividend",
		emptyScenario: "A default scenario has been created.",
		emptyTable: "No yearly data is available.",
		emptyMonthlyTable: "No monthly data is available.",
		deleteConfirm: "Delete the current scenario?",
		maxScenarios: "You can compare up to five scenarios at once.",
		yearlyToggleOpen: "Show monthly details",
		yearlyToggleClose: "Hide monthly details",
		yearlyToggleOpenNamed: "Show monthly details for year {0}",
		yearlyToggleCloseNamed: "Hide monthly details for year {0}",
		monthlyDetailsTitle: "Monthly Details",
		tableHeaderMonth: "Month",
		tableHeaderSpendingCoverage: "Spending Coverage",
		tableHeaderYearEndPrice: "Year-End Price",
		tableHeaderMonthlyDividend: "Monthly Dividend",
		tableHeaderMonthlySpending: "Monthly Spending",
		tableHeaderMonthlyGap: "Monthly Gap",
		tableHeaderSoldShares: "Sold Shares",
		tableHeaderReinvestedShares: "Reinvested Shares",
		tableHeaderMonthEndPrice: "Month-End Price",
		tableHeaderMonthEndShares: "Month-End Shares",
		tableHeaderMonthEndCashReserve: "Month-End Cash Reserve",
		tableHeaderMonthEndMarketValue: "Month-End Market Value",
		tableHeaderMonthEndTotalWealth: "Month-End Total Wealth",
		yearlyDetailGuide:
			"Yearly and monthly tables use the same column family. Dividend, spending, coverage, gap, sold shares, and reinvested shares are period totals, while price, shares, cash reserve, market value, and total wealth are period-end values.",
		summarySustainablePeriod: "Sustainable Period",
		summaryFinalWealth: "Final Total Wealth",
		summaryDepletionYear: "Depletion",
		summaryNotDepleted: "Not Depleted",
		summaryDeficitStart: "Deficit Starts",
		summaryNoDeficit: "No Deficit",
		summaryWealthDeclineStart: "Total Wealth Decline Starts",
		summaryNoWealthDecline: "No Wealth Decline",
		summaryCapitalDrawdownStart: "Principal Drawdown Starts",
		summaryNoPrincipalDrawdown: "No Principal Drawdown",
		summaryYearsLater: "In {0} years",
		summaryYearsOrMore: "{0}+ years",
		summaryWithinHorizon: "Sustainable within the simulation horizon",
		summaryOverflowYear: "Stopped: numbers exceeded the representable range",
		summaryLatestCoverage: "Latest Spending Coverage",
		summaryNoSpending: "No Spending",
		// ko 화면에도 "y" · " Copy" 가 박혀 있었다(검토 지적 2026-10-29) - 레이아웃 문구로.
		yearsShort: "{0}y",
		scenarioCopyName: "{0} Copy",
		seriesAnnualDividend: "Annual Dividend",
		seriesAnnualSpending: "Annual Spending",
		seriesAnnualGap: "Annual Gap",
		seriesTotalWealth: "Total Wealth",
		seriesMarketValue: "Market Value",
		seriesCashReserve: "Cash Reserve",
		// 차트 x 축 제목 · 툴팁 제목(2026-10-08 S79: 축은 한국어 화면에도 "Year" 고정, 툴팁 · 키보드 알림 제목은 숫자만 "42").
		chartAxisYear: "Year",
		chartYearTitle: "Year {0}",
		timelinePhaseStable: "Spending Covered",
		timelinePhaseDeficit: "Deficit",
		timelinePhaseWealthDecline: "Wealth Decline",
		timelinePhaseDrawdown: "Principal Drawdown",
		timelinePhaseDepleted: "Depleted",
		...i18nOverrides,
	};

	// 앱 로케일을 쓴다. stock-charts.ts 의 resolveLocale 과 같은 규칙이다 - 이 파일들은 클래식 스크립트라
	// import 를 쓸 수 없어 규칙을 옮겨 적고, compactNumberParity 옆의 selectorsResolve 처럼 테스트로 묶는다.
	// 예전에는 이 파일만 로케일을 따로 정해, 같은 화면 안에서도 숫자 자릿수 구분이 갈릴 수 있었다
	// (compoundSimulator 는 "ko-KR" 고정, stockSimulator 는 undefined = 브라우저 로케일).
	const appLocale =
		document.body?.dataset?.locale ||
		document.documentElement?.lang ||
		navigator.language ||
		"ko-KR";
	const currencyFormatter = new Intl.NumberFormat(appLocale, {
		maximumFractionDigits: 0,
	});
	// 퍼센트 표시 자릿수. 반올림 판정이 이 값과 어긋나면 음의 영이 새어 나가므로 한 곳에 둔다.
	const PERCENT_SCALE = 2;
	const percentFormatter = new Intl.NumberFormat(appLocale, {
		minimumFractionDigits: PERCENT_SCALE,
		maximumFractionDigits: PERCENT_SCALE,
	});
	const shareFormatter = new Intl.NumberFormat(appLocale, {
		minimumFractionDigits: 0,
		maximumFractionDigits: 4,
	});

	const elements = {
		addButton: document.getElementById("stockSimulatorAddScenario"),
		duplicateButton: document.getElementById("stockSimulatorDuplicateScenario"),
		deleteButton: document.getElementById("stockSimulatorDeleteScenario"),
		resetButton: document.getElementById("stockSimulatorResetStorage"),
		scenarioList: document.getElementById("stockSimulatorScenarioList"),
		form: document.getElementById("stockSimulatorForm"),
		summaryCards: document.getElementById("stockSimulatorSummaryCards"),
		timelineList: document.getElementById("stockSimulatorTimelineList"),
		yearlyTableBody: document.getElementById("stockSimulatorYearlyTableBody"),
		cashFlowChartCanvas: document.getElementById("stockSimulatorCashFlowChart"),
		assetChartCanvas: document.getElementById("stockSimulatorAssetChart"),
		principalPreview: document.getElementById("stockSimulatorPrincipalPreview"),
		currentPricePreview: document.getElementById(
			"stockSimulatorCurrentPricePreview",
		),
		annualSpendingPreview: document.getElementById(
			"stockSimulatorAnnualSpendingPreview",
		),
	};

	let state = loadState();
	let cashFlowChart = null;
	let assetChart = null;
	let hydratingForm = false;
	const expandedYearRows = new Map();

	bindEvents();
	render();

	function bindEvents() {
		if (elements.addButton) {
			elements.addButton.addEventListener("click", handleAddScenario);
		}
		if (elements.duplicateButton) {
			elements.duplicateButton.addEventListener(
				"click",
				handleDuplicateScenario,
			);
		}
		if (elements.deleteButton) {
			elements.deleteButton.addEventListener("click", handleDeleteScenario);
		}
		if (elements.resetButton) {
			elements.resetButton.addEventListener("click", handleResetScenarios);
		}
		if (elements.form) {
			elements.form.addEventListener("input", handleFormChange);
			elements.form.addEventListener("change", handleFormChange);
		}
		if (elements.yearlyTableBody) {
			elements.yearlyTableBody.addEventListener("click", handleYearlyTableToggle);
		}
	}

	function loadState() {
		try {
			const raw = localStorage.getItem(STORAGE_KEY);
			if (!raw) {
				return createDefaultState();
			}
			const parsed = JSON.parse(raw);
			return sanitizeState(parsed);
		} catch (error) {
			console.warn("stockSimulator load failed", error);
			return createDefaultState();
		}
	}

	function saveState() {
		try {
			localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
		} catch (error) {
			console.warn("stockSimulator save failed", error);
		}
	}

	function createDefaultState() {
		const defaultScenario = createDefaultScenario(1);
		return {
			version: STORAGE_SCHEMA_VERSION,
			scenarios: [defaultScenario],
			activeScenarioId: defaultScenario.id,
			metric: "spendingCoveragePct",
		};
	}

	function sanitizeState(raw) {
		const legacyDefaultYears = raw?.version == null;
		const scenarios = Array.isArray(raw?.scenarios)
			? raw.scenarios
					.slice(0, MAX_SCENARIOS)
					.map((scenario, index) =>
						normalizeScenario(
							migrateLegacyScenario(scenario, legacyDefaultYears),
							index + 1,
						),
					)
			: [];

		if (!scenarios.length) {
			return createDefaultState();
		}

		const activeScenarioId = scenarios.some(
			(scenario) => scenario.id === raw.activeScenarioId,
		)
			? raw.activeScenarioId
			: scenarios[0].id;

		return {
			version: STORAGE_SCHEMA_VERSION,
			scenarios,
			activeScenarioId,
			metric: METRICS[raw.metric] ? raw.metric : "spendingCoveragePct",
		};
	}

	function migrateLegacyScenario(scenario, shouldExpandYears) {
		if (!shouldExpandYears || scenario?.years !== 20) {
			return scenario;
		}

		return {
			...scenario,
			years: MAX_SIMULATION_YEARS,
		};
	}

	function normalizeScenario(rawScenario, index) {
		const scenario = rawScenario || {};
		return {
			id:
				typeof scenario.id === "string" && scenario.id
					? scenario.id
					: createId(),
			name: normalizeName(scenario.name, index),
			principal: clampNumber(
				scenario.principal,
				10000,
				100000000000,
				1000000000,
			),
			currentPrice: clampNumber(scenario.currentPrice, 1, 1000000000, 100000),
			annualPriceGrowthPct: clampNumber(
				scenario.annualPriceGrowthPct,
				-100,
				300,
				4,
			),
			dividendYieldPct: clampNumber(scenario.dividendYieldPct, 0, 100, 4),
			annualDividendGrowthPct: clampNumber(
				scenario.annualDividendGrowthPct,
				-100,
				300,
				4,
			),
			annualSpending: clampNumber(
				scenario.annualSpending,
				0,
				100000000000,
				30000000,
			),
			annualSpendingGrowthPct: clampNumber(
				scenario.annualSpendingGrowthPct,
				-100,
				300,
				7.2,
			),
			years: Math.round(
				clampNumber(scenario.years, 1, MAX_SIMULATION_YEARS, 100),
			),
			reinvestDividends: Boolean(scenario.reinvestDividends),
		};
	}

	function normalizeName(value, index) {
		const trimmed = typeof value === "string" ? value.trim() : "";
		if (trimmed) {
			return trimmed.slice(0, 40);
		}
		return `${i18n.defaultScenarioName} ${index}`;
	}

	function createDefaultScenario(index) {
		return normalizeScenario(
			{
				id: createId(),
				name: `${i18n.defaultScenarioName} ${index}`,
				principal: 1000000000,
				currentPrice: 100000,
				annualPriceGrowthPct: 4,
				dividendYieldPct: 4,
				annualDividendGrowthPct: 4,
				annualSpending: 30000000,
				annualSpendingGrowthPct: 7.2,
				years: 100,
				reinvestDividends: true,
			},
			index,
		);
	}

	function createId() {
		if (typeof globalThis.crypto?.randomUUID === "function") {
			return globalThis.crypto.randomUUID();
		}
		return `scenario-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
	}

	function clampNumber(value, min, max, fallback) {
		const number = Number(value);
		if (!Number.isFinite(number)) {
			return fallback;
		}
		return Math.min(max, Math.max(min, number));
	}

	function getActiveScenario() {
		return (
			state.scenarios.find(
				(scenario) => scenario.id === state.activeScenarioId,
			) || state.scenarios[0]
		);
	}

	function handleAddScenario() {
		if (state.scenarios.length >= MAX_SCENARIOS) {
			globalThis.alert(i18n.maxScenarios);
			return;
		}

		const scenario = createDefaultScenario(state.scenarios.length + 1);
		state.scenarios = [...state.scenarios, scenario];
		state.activeScenarioId = scenario.id;
		saveState();
		render();
	}

	function handleDuplicateScenario() {
		if (state.scenarios.length >= MAX_SCENARIOS) {
			globalThis.alert(i18n.maxScenarios);
			return;
		}

		const activeScenario = getActiveScenario();
		if (!activeScenario) {
			return;
		}

		const duplicate = normalizeScenario(
			{
				...activeScenario,
				id: createId(),
				name: i18n.scenarioCopyName.replace("{0}", () => activeScenario.name),
			},
			state.scenarios.length + 1,
		);
		state.scenarios = [...state.scenarios, duplicate];
		state.activeScenarioId = duplicate.id;
		saveState();
		render();
	}

	function handleDeleteScenario() {
		if (state.scenarios.length <= 1) {
			return;
		}
		if (!globalThis.confirm(i18n.deleteConfirm)) {
			return;
		}

		state.scenarios = state.scenarios.filter(
			(scenario) => scenario.id !== state.activeScenarioId,
		);
		state.activeScenarioId = state.scenarios[0].id;
		saveState();
		render();
	}

	function handleResetScenarios() {
		try {
			localStorage.removeItem(STORAGE_KEY);
		} catch (error) {
			console.warn("stockSimulator reset failed", error);
		}
		state = createDefaultState();
		saveState();
		render();
	}

	function handleFormChange(event) {
		if (hydratingForm) {
			return;
		}
		const activeScenario = getActiveScenario();
		if (!activeScenario) {
			return;
		}

		const field = event.target?.name;
		if (!field) {
			return;
		}

		const nextScenarios = state.scenarios.map((scenario, index) => {
			if (scenario.id !== activeScenario.id) {
				return scenario;
			}

			return applyScenarioFieldChange(scenario, index + 1, field, event.target);
		});

		state.scenarios = nextScenarios;
		saveState();
		render({ skipForm: true });
	}

	function applyScenarioFieldChange(scenario, index, field, target) {
		const nextScenario = { ...scenario };

		if (field === "name") {
			nextScenario.name = normalizeName(target.value, index);
			return normalizeScenario(nextScenario, index);
		}

		if (field === "reinvestDividends") {
			nextScenario.reinvestDividends = Boolean(target.checked);
			return normalizeScenario(nextScenario, index);
		}

		// 숫자 칸을 비우는 중이면 값을 바꾸지 않는다 - Number("") 이 0 이라 원금이 최솟값 N 만 원으로 저장됐다(검토 지적 2026-10-29).
		if (String(target.value).trim() === "") {
			return scenario;
		}

		if (field === "years") {
			nextScenario.years = Math.round(
				clampNumber(target.value, 1, MAX_SIMULATION_YEARS, scenario.years),
			);
			return normalizeScenario(nextScenario, index);
		}

		nextScenario[field] = normalizeScenarioNumericField(
			field,
			target.value,
			scenario[field],
		);
		return normalizeScenario(nextScenario, index);
	}

	function normalizeScenarioNumericField(field, value, fallback) {
		if (field === "principal") {
			return clampNumber(value, 10000, 100000000000, fallback);
		}

		if (field === "currentPrice") {
			return clampNumber(value, 1, 1000000000, fallback);
		}

		if (field === "annualSpending") {
			return clampNumber(value, 0, 100000000000, fallback);
		}

		if (
			field === "annualPriceGrowthPct" ||
			field === "annualDividendGrowthPct" ||
			field === "annualSpendingGrowthPct"
		) {
			// 입력 칸 max="200" 과 같은 상한 - 250 을 넣으면 칸은 잘못된 값 표시인데 계산은 250 이었다(검토 지적 2026-10-29).
			return clampNumber(value, -100, 200, fallback);
		}

		if (field === "dividendYieldPct") {
			return clampNumber(value, 0, 100, fallback);
		}

		return clampNumber(value, -100, 100000000000, fallback);
	}

	function buildSimulationMap() {
		return new Map(
			state.scenarios.map((scenario) => [
				scenario.id,
				simulateScenario(scenario),
			]),
		);
	}

	function handleYearlyTableToggle(event) {
		const toggleButton = event.target?.closest?.("[data-year-toggle]");
		if (!toggleButton) {
			return;
		}

		const year = Number(toggleButton.getAttribute("data-year-toggle"));
		if (!Number.isFinite(year)) {
			return;
		}

		toggleYearlyDetails(year);
	}

	function toggleYearlyDetails(year) {
		const activeScenario = getActiveScenario();
		if (!activeScenario) {
			return;
		}

		const existingYears = expandedYearRows.get(activeScenario.id) || new Set();
		const nextYears = new Set(existingYears);
		if (nextYears.has(year)) {
			nextYears.delete(year);
		} else {
			nextYears.add(year);
		}

		expandedYearRows.set(activeScenario.id, nextYears);
		render({ skipForm: true });
		// 표를 다시 그리면 누른 단추가 사라져 포커스가 문서 처음으로 갔다 - 같은 해 단추로 돌려놓는다(검토 지적 2026-10-29).
		(document.querySelector(`[data-year-toggle="${year}"]`) as HTMLElement | null)?.focus();
	}

	function isYearExpanded(scenarioId, year) {
		return expandedYearRows.get(scenarioId)?.has(year) === true;
	}

	function render(options = {}) {
		const simulations = buildSimulationMap();
		if (!options.skipForm) {
			renderForm();
		}
		renderFieldPreviews();
		renderScenarioList(simulations);
		renderSummaryCards(simulations);
		renderCashFlowChart(simulations);
		renderAssetChart(simulations);
		renderTimelineComparison(simulations);
		renderYearlyTable(simulations);
	}

	function renderForm() {
		const activeScenario = getActiveScenario();
		if (!activeScenario || !elements.form) {
			return;
		}

		hydratingForm = true;
		elements.form.elements.name.value = activeScenario.name;
		elements.form.elements.principal.value = activeScenario.principal;
		elements.form.elements.currentPrice.value = activeScenario.currentPrice;
		elements.form.elements.annualPriceGrowthPct.value =
			activeScenario.annualPriceGrowthPct;
		elements.form.elements.dividendYieldPct.value =
			activeScenario.dividendYieldPct;
		elements.form.elements.annualDividendGrowthPct.value =
			activeScenario.annualDividendGrowthPct;
		elements.form.elements.annualSpending.value = activeScenario.annualSpending;
		elements.form.elements.annualSpendingGrowthPct.value =
			activeScenario.annualSpendingGrowthPct;
		elements.form.elements.years.value = activeScenario.years;
		elements.form.elements.reinvestDividends.checked =
			activeScenario.reinvestDividends;
		hydratingForm = false;
	}

	function renderFieldPreviews() {
		if (!elements.form) {
			return;
		}

		if (elements.principalPreview) {
			elements.principalPreview.textContent = formatInputPreview(
				elements.form.elements.principal?.value,
			);
		}

		if (elements.currentPricePreview) {
			elements.currentPricePreview.textContent = formatInputPreview(
				elements.form.elements.currentPrice?.value,
			);
		}

		if (elements.annualSpendingPreview) {
			elements.annualSpendingPreview.textContent = formatInputPreview(
				elements.form.elements.annualSpending?.value,
			);
		}
	}

	function renderScenarioList(simulations) {
		if (!elements.scenarioList) {
			return;
		}

		if (!state.scenarios.length) {
			elements.scenarioList.innerHTML = `
				<div class="rounded-box border border-dashed border-base-300 bg-base-100 px-4 py-5 text-sm text-base-content/60">
					${i18n.emptyScenario}
				</div>`;
			return;
		}

		elements.scenarioList.innerHTML = state.scenarios
			.map((scenario, index) => {
				const simulation = simulations.get(scenario.id);
				const summary = simulation ? simulation.summary : null;
				const active = scenario.id === state.activeScenarioId;
				// 머리 줄은 자리가 모자라면 '현재 편집' 배지를 아래로 내린다 - 글꼴 200% 의 320px 에서 이름 묶음 + 한 줄 배지가
				// 카드보다 넓어 페이지를 41px 밀었다(실측 2026-09-17).
				return `
					<button type="button"
						class="w-full rounded-box border p-4 text-left transition ${
							active
								? "border-primary bg-primary/5 shadow-sm"
								: "border-base-300 bg-base-100 hover:border-base-content/20 hover:bg-base-200/40"
						}"
						data-scenario-id="${scenario.id}">
						<div class="flex flex-wrap items-start justify-between gap-3">
							<div class="flex items-start gap-3">
								<span class="mt-1 h-3 w-3 rounded-full ${COLOR_CLASSES[index % COLOR_CLASSES.length]}"></span>
								<div class="space-y-1">
									<p class="font-semibold text-base-content">${escapeHtml(scenario.name)}</p>
									<p class="text-xs text-base-content/60">${i18n.yearsShort.replace("{0}", String(scenario.years))} · ${
										scenario.reinvestDividends
											? i18n.reinvestOn
											: i18n.reinvestOff
									}</p>
								</div>
							</div>
							${
								active
									? `<span class="badge badge-primary badge-sm badge-outline">${i18n.activeScenario}</span>`
									: ""
							}
						</div>
						<div class="mt-4 grid grid-cols-2 gap-3 text-sm">
							<div>
								<p class="text-xs text-base-content/60">${i18n.summarySustainablePeriod}</p>
								<p class="mt-1 font-semibold text-base-content">${summary ? formatSustainablePeriod(summary, scenario.years) : "-"}</p>
							</div>
							<div>
								<p class="text-xs text-base-content/60">${i18n.summaryDeficitStart}</p>
								<p class="mt-1 font-semibold text-base-content">${summary ? formatOptionalYear(summary.firstDeficitYear, i18n.summaryNoDeficit) : "-"}</p>
							</div>
						</div>
					</button>`;
			})
			.join("");

		Array.from(
			elements.scenarioList.querySelectorAll("[data-scenario-id]"),
		).forEach((button) => {
			button.addEventListener("click", () => {
				const scenarioId = button.dataset.scenarioId;
				state.activeScenarioId = scenarioId;
				saveState();
				render();
				focusScenario(elements.scenarioList, scenarioId);
			});
		});
	}

	function renderSummaryCards(simulations) {
		if (!elements.summaryCards) {
			return;
		}

		const activeScenario = getActiveScenario();
		const simulation = activeScenario
			? simulations.get(activeScenario.id)
			: null;
		const summary = simulation ? simulation.summary : null;
		if (!summary) {
			elements.summaryCards.innerHTML = "";
			return;
		}

		const cards = [
			{
				label: i18n.summarySustainablePeriod,
				value: formatSustainablePeriod(summary, activeScenario.years),
				note: summary.depletionYear
					? `${i18n.summaryDepletionYear}: ${formatYearOffset(summary.depletionYear)}`
					: summary.overflowYear
						? `${i18n.summaryOverflowYear}: ${formatYearOffset(summary.overflowYear)}`
						: i18n.summaryWithinHorizon,
			},
			{
				label: i18n.summaryDeficitStart,
				value: formatOptionalYear(
					summary.firstDeficitYear,
					i18n.summaryNoDeficit,
				),
			},
			{
				label: i18n.summaryWealthDeclineStart,
				value: formatOptionalYear(
					summary.firstWealthDeclineYear,
					i18n.summaryNoWealthDecline,
				),
			},
			{
				label: i18n.summaryCapitalDrawdownStart,
				value: formatOptionalYear(
					summary.firstShareSaleYear,
					i18n.summaryNoPrincipalDrawdown,
				),
			},
			{
				label: i18n.summaryDepletionYear,
				value: formatDepletionValue(summary.depletionYear),
				note: summary.firstShareSaleYear
					? `${i18n.summaryCapitalDrawdownStart}: ${formatYearOffset(summary.firstShareSaleYear)}`
					: i18n.summaryNoPrincipalDrawdown,
			},
		];

		elements.summaryCards.innerHTML = cards
			.map(
				(card) => `
					<div class="rounded-box border border-base-300 bg-base-100 px-4 py-4 shadow-sm">
						<p class="text-xs font-medium text-base-content/60">${card.label}</p>
						<p class="mt-3 text-2xl font-semibold text-base-content">${card.value}</p>
						<p class="mt-2 text-sm text-base-content/60">${escapeHtml(card.note || activeScenario.name)}</p>
					</div>`,
			)
			.join("");
	}

	function renderTimelineComparison(simulations) {
		if (!elements.timelineList) {
			return;
		}

		const maxYears = state.scenarios.reduce(
			(accumulator, scenario) => Math.max(accumulator, scenario.years),
			1,
		);
		const bestScenarioIds = buildBestScenarioSet(simulations);

		elements.timelineList.innerHTML = state.scenarios
			.map((scenario) => {
				const simulation = simulations.get(scenario.id);
				const summary = simulation.summary;
				const active = scenario.id === state.activeScenarioId;
				const isBestChoice =
					state.scenarios.length > 1 && bestScenarioIds.has(scenario.id);
				const segments = buildTimelineSegments(
					simulation.records,
					scenario.years,
					maxYears,
				);
				const markers = buildTimelineMarkers(summary, scenario.years, maxYears);
				return `
					<div
						class="rounded-box border px-4 py-4 transition cursor-pointer ${
							active
								? "border-primary bg-primary/5 shadow-sm"
								: "border-base-300 bg-base-100 hover:border-base-content/20"
						}"
						data-scenario-id="${scenario.id}">
						<div class="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
							<div class="space-y-1">
								<div class="flex flex-wrap items-center gap-2">
									<p class="font-semibold text-base-content">${escapeHtml(scenario.name)}</p>
									${
										isBestChoice
											? `<span class="badge badge-success badge-sm badge-outline">${escapeHtml(i18n.compareBestChoice)}</span>`
											: ""
									}
								</div>
									<p class="text-xs text-base-content/60">${i18n.yearsShort.replace("{0}", String(scenario.years))} · ${
										scenario.reinvestDividends
											? i18n.reinvestOn
											: i18n.reinvestOff
									}</p>
								<div class="flex flex-wrap gap-2 text-2xs leading-5 text-base-content/70">
									<span class="rounded-full border border-base-300 bg-base-200/70 px-2 py-1">${escapeHtml(i18n.summaryLatestCoverage)} ${escapeHtml(formatCoveragePercent(summary.finalSpendingCoveragePct))}</span>
									<span class="rounded-full border border-base-300 bg-base-200/70 px-2 py-1">${escapeHtml(i18n.summaryFinalWealth)} <span class="amount-value">${escapeHtml(formatCompactCurrency(summary.finalWealth))}</span></span>
								</div>
								<div class="mt-2 flex flex-wrap gap-2 text-2xs leading-5 text-base-content/70">
									${buildScenarioConfigurationBadges(scenario)}
								</div>
							</div>
							<div class="text-sm font-medium text-base-content/70 break-keep">${formatSustainablePeriod(summary, scenario.years)}</div>
						</div>
						<div class="mt-4 space-y-3">
							<div class="relative h-4 overflow-hidden rounded-full bg-base-300 ring-1 ring-base-content/10">
								${segments
									.map(
										(segment) => `
											<span
												class="absolute inset-y-0 ${segment.className}"
												style="left: ${segment.leftPct}%; width: ${segment.widthPct}%;"></span>`,
									)
									.join("")}
								${markers
									.map(
										(marker) => `
											<span
												class="absolute inset-y-0 w-px bg-base-content/60"
												style="left: ${marker.leftPct}%;"></span>`,
									)
									.join("")}
							</div>
							<div class="flex items-center justify-between text-2xs text-base-content/60">
								<span>${i18n.yearsShort.replace("{0}", "0")}</span>
								<span>${i18n.yearsShort.replace("{0}", String(scenario.years))}</span>
							</div>
							<div class="flex flex-wrap gap-2 text-xs text-base-content/70">
								${buildTimelineEventBadges(summary)}
							</div>
						</div>
					</div>`;
			})
			.join("");

		bindScenarioSelection(elements.timelineList);
	}

	function buildBestScenarioSet(simulations) {
		// 기간이 다른 시나리오끼리는 가장 짧은 기간으로 잘라 견준다(2026-11-02 사용자 결정) - 그대로 견주면 "30 년 고갈 없음" 보다
		// "100 년 중 60 년차 고갈" 이 더 오래 버틴 것으로 나와 위로 왔다.
		const horizonYears = Math.min(
			...state.scenarios.map((scenario) => Number(scenario.years) || 0),
		);
		const sameDuration = state.scenarios.every(
			(scenario) => Number(scenario.years) === horizonYears,
		);
		const entries = state.scenarios
			.map((scenario) => ({
				scenarioId: scenario.id,
				values: buildComparisonValues(
					simulations.get(scenario.id)?.summary,
					scenario.years,
					horizonYears,
					sameDuration,
				),
			}))
			.sort(compareComparisonEntries);

		if (!entries.length) {
			return new Set();
		}

		const bestEntry = entries[0];
		return new Set(
			entries
				.filter((entry) => compareComparisonEntries(entry, bestEntry) === 0)
				.map((entry) => entry.scenarioId),
		);
	}

	// horizonYears: 견줄 공통 기간(가장 짧은 시나리오). 그 뒤의 일은 없던 것으로 본다. 마지막 해 값(커버리지 · 자산)은 기간이 다르면
	// 서로 다른 해의 값이라 견주지 않는다(sameDuration = false 면 모두 같은 값).
	function buildComparisonValues(
		summary,
		simulationYears,
		horizonYears = simulationYears,
		sameDuration = true,
	) {
		return {
			// 연 단위보다 먼저 본다. 같은 해에 고갈해도 몇 달 더 버틴 쪽이 실제로 낫다.
			sustainableMonths: Math.min(
				Number(summary?.sustainableMonths || 0),
				horizonYears * 12,
			),
			sustainableYears: Math.min(
				Number(summary?.sustainableYears || 0),
				horizonYears,
			),
			drawdownStartYear: normalizeComparisonYear(
				summary?.firstShareSaleYear,
				horizonYears,
			),
			finalCoveragePct: sameDuration
				? normalizeComparisonCoverage(summary?.finalSpendingCoveragePct)
				: 0,
			finalWealth: sameDuration ? Number(summary?.finalWealth || 0) : 0,
			firstDeficitYear: normalizeComparisonYear(
				summary?.firstDeficitYear,
				horizonYears,
			),
			firstWealthDeclineYear: normalizeComparisonYear(
				summary?.firstWealthDeclineYear,
				horizonYears,
			),
		};
	}

	// 공통 기간 안에 일어나지 않은 일(없거나 그 뒤)은 "기간 끝까지 없음" 으로 같게 본다.
	function normalizeComparisonYear(year, horizonYears) {
		return year && Number(year) <= horizonYears ? Number(year) : horizonYears + 1;
	}

	function normalizeComparisonCoverage(value) {
		if (value === null || value === undefined) {
			return Number.POSITIVE_INFINITY;
		}

		return Number(value);
	}

	function compareComparisonEntries(left, right) {
		return (
			compareDescendingNumber(
				left.values.sustainableMonths,
				right.values.sustainableMonths,
			) ||
			compareDescendingNumber(
				left.values.sustainableYears,
				right.values.sustainableYears,
			) ||
			compareDescendingNumber(
				left.values.drawdownStartYear,
				right.values.drawdownStartYear,
			) ||
			compareDescendingNumber(
				left.values.finalCoveragePct,
				right.values.finalCoveragePct,
			) ||
			compareDescendingNumber(
				left.values.finalWealth,
				right.values.finalWealth,
			) ||
			compareDescendingNumber(
				left.values.firstDeficitYear,
				right.values.firstDeficitYear,
			) ||
			compareDescendingNumber(
				left.values.firstWealthDeclineYear,
				right.values.firstWealthDeclineYear,
			)
		);
	}

	function compareDescendingNumber(left, right) {
		if (left === right) {
			return 0;
		}

		return left > right ? -1 : 1;
	}

	function renderYearlyTable(simulations) {
		if (!elements.yearlyTableBody) {
			return;
		}

		const activeScenario = getActiveScenario();
		const simulation = activeScenario
			? simulations.get(activeScenario.id)
			: null;
		const yearlyRecords = simulation?.records.slice(1) || [];
		if (!yearlyRecords.length) {
			elements.yearlyTableBody.innerHTML = `
				<tr>
					<td colspan="12" class="py-8 text-center text-sm text-base-content/60">${i18n.emptyTable}</td>
				</tr>`;
			return;
		}

		const firstDeficitYear = simulation.summary.firstDeficitYear;
		const firstWealthDeclineYear = simulation.summary.firstWealthDeclineYear;
		const activeScenarioId = activeScenario?.id;
		elements.yearlyTableBody.innerHTML = yearlyRecords
			.map(
				(record) => {
					// 접힌 해의 월별 표까지 미리 그리면 안 보는 칸이 대부분이다 - 실측 2026-09-11: 표 43 개 중 42 개가 숨어
					// 있고 칸 7,110 개 중 6,552 개(92%)가 그 안이었다(DOM 8,483 노드 · 454KB).
					// 펼칠 때 표 전체를 다시 그리므로(toggleYearlyDetails -> render) 그때 만들면 된다.
					const expanded = isYearExpanded(activeScenarioId, record.year);
					return `
					<tr class="${resolveYearlyRowClass(record, firstDeficitYear, firstWealthDeclineYear)}">
						<td class="font-medium">
							<button
								type="button"
								class="inline-flex items-center gap-2 rounded-full px-2 py-1 text-left hover:bg-base-200"
								data-year-toggle="${record.year}"
								aria-expanded="${expanded ? "true" : "false"}"
								aria-controls="${yearlyDetailRowId(record.year)}"
								aria-label="${escapeHtml(yearlyToggleName(record.year, expanded))}"
							>
								<span class="inline-flex h-5 w-5 items-center justify-center rounded-full border border-base-300 bg-base-100 text-xs">${expanded ? "-" : "+"}</span>
								<span>${record.year}</span>
							</button>
						</td>
						<td class="amount-value">${formatCurrency(record.sharePrice)}</td>
						<td class="amount-value">${formatCurrency(record.annualDividend)}</td>
						<td class="amount-value">${formatCurrency(record.annualSpending)}</td>
						<td class="amount-value ${Math.round(record.annualGap) < 0 ? "font-semibold text-error" : "text-success"}">${formatCurrency(record.annualGap)}</td>
						<td class="${record.spendingCoveragePct !== null && roundPercent(record.spendingCoveragePct) < 100 ? "font-semibold sim-text-warn" : ""}">${formatCoveragePercent(record.spendingCoveragePct)}</td>
						<td class="amount-value">${formatShares(record.soldSharesForSpending)}</td>
						<td class="amount-value">${formatShares(record.reinvestedShares)}</td>
						<td class="amount-value">${formatShares(record.shares)}</td>
						<td class="amount-value">${formatCurrency(record.cashReserve)}</td>
						<td class="amount-value">${formatCurrency(record.marketValue)}</td>
						<td class="amount-value">${formatCurrency(record.totalWealth)}</td>
					</tr>
					<tr id="${yearlyDetailRowId(record.year)}" class="${expanded ? "" : "hidden"}">
						<td colspan="12" class="bg-base-100/80 px-4 py-4">${expanded ? renderMonthlyDetailsTable(record) : ""}</td>
					</tr>`;
				},
			)
			.join("");
	}

	// 수량 칸도 amount-value 로 감싼다 - 금액 숨김은 자산 현황·활동 목록에서 수량까지 가린다
// (실측 2026-09-11: 이 시뮬레이터의 수량 칸 40개만 숨김을 켜도 그대로 보였다).
function renderMonthlyDetailsTable(record) {
		const monthlyRecords = Array.isArray(record?.monthlyRecords)
			? record.monthlyRecords
			: [];
		if (!monthlyRecords.length) {
			return `<div class="rounded-box border border-dashed border-base-300 px-4 py-6 text-center text-sm text-base-content/60">${escapeHtml(i18n.emptyMonthlyTable)}</div>`;
		}

		// 표 이름(aria-label)에 연도를 넣는다 - 연도마다 표가 하나씩이라 이름이 같으면 구분이 안 된다(실측 2026-09-09: 이름 없는 표 42개가 전부 이 표).
		return `
			<div class="space-y-3">
				<div class="text-sm font-semibold text-base-content">${escapeHtml(i18n.monthlyDetailsTitle)}</div>
				<p class="text-xs leading-5 text-base-content/60">${escapeHtml(i18n.yearlyDetailGuide)}</p>
				<div class="overflow-x-auto">
					<table class="table data-table" aria-label="${escapeHtml(i18n.monthlyDetailsTitle)} ${escapeHtml(String(record.year))}">
						<thead>
							<tr>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonth)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthEndPrice)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthlyDividend)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthlySpending)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderSpendingCoverage)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthlyGap)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderSoldShares)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderReinvestedShares)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthEndShares)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthEndCashReserve)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthEndMarketValue)}</th>
								<th scope="col">${escapeHtml(i18n.tableHeaderMonthEndTotalWealth)}</th>
							</tr>
						</thead>
						<tbody>
							${monthlyRecords
								.map(
									(monthRecord) => `
										<tr class="${resolveMonthlyRowClass(monthRecord)}">
											<td>${escapeHtml(formatMonthLabel(monthRecord.month))}</td>
											<td class="amount-value">${formatCurrency(monthRecord.sharePrice)}</td>
											<td class="amount-value">${formatCurrency(monthRecord.monthlyDividend)}</td>
											<td class="amount-value">${formatCurrency(monthRecord.monthlySpending)}</td>
											<td class="${monthRecord.monthlyCoveragePct !== null && roundPercent(monthRecord.monthlyCoveragePct) < 100 ? "font-semibold sim-text-warn" : ""}">${formatCoveragePercent(monthRecord.monthlyCoveragePct)}</td>
											<td class="amount-value ${Math.round(monthRecord.monthlyGap) < 0 ? "font-semibold text-error" : "text-success"}">${formatCurrency(monthRecord.monthlyGap)}</td>
											<td class="amount-value">${formatShares(monthRecord.soldSharesForSpending)}</td>
											<td class="amount-value">${formatShares(monthRecord.reinvestedShares)}</td>
											<td class="amount-value">${formatShares(monthRecord.shares)}</td>
											<td class="amount-value">${formatCurrency(monthRecord.cashReserve)}</td>
											<td class="amount-value">${formatCurrency(monthRecord.marketValue)}</td>
											<td class="amount-value">${formatCurrency(monthRecord.totalWealth)}</td>
										</tr>`,
								)
								.join("")}
						</tbody>
					</table>
				</div>
			</div>`;
	}

	function resolveMonthlyRowClass(monthRecord) {
		if (monthRecord.totalWealth <= 0) {
			return "sim-tint-depleted";
		}
		if (monthRecord.soldSharesForSpending > 0) {
			return "sim-tint-drawdown";
		}
		if (monthRecord.monthlyGap < 0) {
			return "sim-tint-deficit";
		}

		return "";
	}

	function formatMonthLabel(month) {
		return currencyFormatter.format(month || 0);
	}

	function renderCashFlowChart(simulations) {
		if (!elements.cashFlowChartCanvas || typeof Chart === "undefined") {
			return;
		}

		const activeScenario = getActiveScenario();
		const records = activeScenario
			? simulations.get(activeScenario.id)?.records || []
			: [];
		const labels = records.map((record) => record.year);
		const datasets = [
			buildLineDataset(
				i18n.seriesAnnualDividend,
				records.map((record) => record.annualDividend),
				"#059669",
				"rgba(5, 150, 105, 0.15)",
			),
			buildLineDataset(
				i18n.seriesAnnualSpending,
				records.map((record) => record.annualSpending),
				"#dc2626",
				"rgba(220, 38, 38, 0.14)",
			),
			buildLineDataset(
				i18n.seriesAnnualGap,
				records.map((record) => record.annualGap),
				"#d97706",
				"rgba(217, 119, 6, 0.14)",
				[6, 4],
			),
		];

		cashFlowChart = upsertCurrencyChart(
			cashFlowChart,
			elements.cashFlowChartCanvas,
			labels,
			datasets,
			true,
			activeMilestones(simulations),
		);
	}

	function renderAssetChart(simulations) {
		if (!elements.assetChartCanvas || typeof Chart === "undefined") {
			return;
		}

		const activeScenario = getActiveScenario();
		const records = activeScenario
			? simulations.get(activeScenario.id)?.records || []
			: [];
		const labels = records.map((record) => record.year);
		const datasets = [
			// 현금이 0 이면 총 자산 = 평가금액이라 두 선이 포개져 평가금액이 안 보였다(2026-10-27). 총 자산을 넓고 옅은 띠로 그어
			// 겹쳐도 가운데 평가금액 선이 비쳐 보이게 한다.
			{
				...buildLineDataset(
					i18n.seriesTotalWealth,
					records.map((record) => record.totalWealth),
					"rgba(37, 99, 235, 0.45)",
					"rgba(37, 99, 235, 0.15)",
				),
				borderWidth: 6,
			},
			buildLineDataset(
				i18n.seriesMarketValue,
				records.map((record) => record.marketValue),
				"#7c3aed",
				"rgba(124, 58, 237, 0.14)",
			),
			buildLineDataset(
				i18n.seriesCashReserve,
				records.map((record) => record.cashReserve),
				"#0f766e",
				"rgba(15, 118, 110, 0.12)",
				[4, 4],
			),
		];

		assetChart = upsertCurrencyChart(
			assetChart,
			elements.assetChartCanvas,
			labels,
			datasets,
			true,
			activeMilestones(simulations),
		);
	}

	function buildLineDataset(
		label,
		data,
		borderColor,
		backgroundColor,
		borderDash,
	) {
		// 선 모양은 공통 규칙(StockCharts.style.line - simulator.jte 가 stock-charts.js 를 이 파일보다 먼저 불러 있다). 색은 이 화면의 계열 색 그대로.
		return (globalThis as any).StockCharts.style.line(borderColor, {
			label,
			data,
			backgroundColor,
			borderDash,
		});
	}

	function activeMilestones(simulations) {
		const activeScenario = getActiveScenario();
		const simulation = activeScenario ? simulations.get(activeScenario.id) : null;
		return chartMilestones(simulation ? simulation.summary : null, {
			deficit: i18n.timelinePhaseDeficit,
			drawdown: i18n.timelinePhaseDrawdown,
			decline: i18n.timelinePhaseWealthDecline,
			depleted: i18n.summaryDepletionYear,
		});
	}

	function upsertCurrencyChart(
		existingChart,
		canvas,
		labels,
		datasets,
		allowNegative,
		milestones = [],
	) {
		if (!existingChart) {
			// 차트 텍스트 대안 플러그인(common.ts). 이 화면은 chart.umd 를 직접 로드해 stock-charts.js 의 등록을 거치지 않는다.
			try {
				const summaryPlugin = (globalThis as any).__chartSummaryInternals?.chartSummaryPlugin;
				if (summaryPlugin && Chart.register) Chart.register(summaryPlugin);
			} catch (e) {}
			const options = buildCurrencyChartOptions(allowNegative);
			options.plugins.simMilestones = { items: milestones };
			return new Chart(canvas, {
				type: "line",
				data: { labels, datasets },
				options,
				plugins: [simMilestonesPlugin],
			});
		}

		// 범례로 숨긴 선은 다시 그려도 숨긴 채로 - datasets 를 새 객체로 바꾸면 숨김 상태(meta)가 지워져 입력할 때마다 되살아났다(검토 지적 2026-10-29).
		const hiddenLabels = new Set(
			existingChart.data.datasets
				.filter((_d: any, i: number) => !existingChart.isDatasetVisible(i))
				.map((d: any) => d.label),
		);
		datasets.forEach((d: any) => {
			if (hiddenLabels.has(d.label)) d.hidden = true;
		});
		existingChart.data.labels = labels;
		existingChart.data.datasets = datasets;
		existingChart.options.plugins.simMilestones = { items: milestones };
		existingChart.options.scales.y.min = allowNegative ? undefined : 0;
		existingChart.update();
		return existingChart;
	}

	function buildCurrencyChartOptions(allowNegative): any {
		return {
			responsive: true,
			maintainAspectRatio: false,
			// 위 여백: 사건 이름(simMilestones) 두 줄 자리.
			layout: { padding: { top: 24 } },
			interaction: {
				mode: "index",
				intersect: false,
			},
			plugins: {
				legend: (globalThis as any).StockCharts.style.legend(),
				tooltip: {
					callbacks: {
						title(items) {
							return items.length ? String(i18n.chartYearTitle).replace("{0}", String(items[0].label)) : "";
						},
						label(context) {
							const value = Number(context.parsed.y || 0);
							return `${context.dataset.label}: ${formatCurrency(value)}`;
						},
					},
				},
			},
			scales: {
				x: (globalThis as any).StockCharts.style.x({
					title: {
						display: true,
						text: i18n.chartAxisYear,
					},
					// 0 ~ 42 년 43 개를 다 찍느라 42 도로 눕혔다(2026-10-27) - 눕히지 않고 몇 개만.
					ticks: { maxTicksLimit: 11 },
				}),
				y: (globalThis as any).StockCharts.style.y({
					min: allowNegative ? undefined : 0,
					ticks: {
						// 눈금은 다른 그래프와 같은 공용 압축 표기("10억") - 이 화면만 "₩10.0억" 이었다(2026-10-28). 요약 칩 · 툴팁은 그대로.
						callback(value) {
							const charts = (globalThis as any).StockCharts;
							return charts && charts.formatCompactNumber
								? charts.formatCompactNumber(Number(value))
								: formatCompactCurrency(Number(value));
						},
					},
				}),
			},
		};
	}

	function bindScenarioSelection(container) {
		if (!container) {
			return;
		}

		Array.from(container.querySelectorAll("[data-scenario-id]")).forEach(
			(element) => {
				element.addEventListener("click", () => {
					const scenarioId = element.dataset.scenarioId;
					if (!scenarioId || scenarioId === state.activeScenarioId) {
						return;
					}

					state.activeScenarioId = scenarioId;
					saveState();
					render();
					focusScenario(container, scenarioId);
				});
			},
		);
	}

	/** 다시 그린 뒤 누른 시나리오 단추로 포커스를 돌려놓는다(키보드로 고르면 다음 Tab 이 문서 처음부터였다, 검토 지적 2026-10-29). */
	function focusScenario(container, scenarioId) {
		if (!container || !scenarioId) return;
		const target = Array.from(container.querySelectorAll("[data-scenario-id]")).find(
			(el: any) => el.dataset.scenarioId === scenarioId,
		) as HTMLElement | undefined;
		target?.focus();
	}

	function buildTimelineSegments(records, scenarioYears, maxYears) {
		const yearlyRecords = records.slice(1);
		if (!yearlyRecords.length) {
			return [
				{
					leftPct: 0,
					widthPct: toTimelinePercent(scenarioYears, maxYears),
					className: "bg-success",
				},
			];
		}

		const segments = [];
		let currentStage = resolveTimelineStage(yearlyRecords[0], records[0]);
		let segmentStart = 0;

		for (let index = 1; index < yearlyRecords.length; index += 1) {
			const record = yearlyRecords[index];
			const previousRecord = records[index];
			const nextStage = resolveTimelineStage(record, previousRecord);

			if (nextStage === currentStage) {
				continue;
			}

			// N 년차 기록은 (N-1, N] 구간이다 - 바뀐 단계는 N-1 부터 칠한다. N 부터 칠하면 마지막 해의 고갈이 폭 0 으로 빠지고 띠가 한 칸씩 늦었다(검토 지적 2026-10-29).
			segments.push(
				createTimelineSegment(
					segmentStart,
					record.year - 1,
					currentStage,
					maxYears,
				),
			);
			currentStage = nextStage;
			segmentStart = record.year - 1;
		}

		segments.push(
			createTimelineSegment(
				segmentStart,
				scenarioYears,
				currentStage,
				maxYears,
			),
		);

		return segments.filter((segment) => segment.widthPct > 0);
	}

	function createTimelineSegment(startYear, endYear, stage, maxYears) {
		return {
			leftPct: toTimelinePercent(startYear, maxYears),
			widthPct: toTimelinePercent(endYear - startYear, maxYears),
			className: resolveTimelineStageClass(stage),
		};
	}

	function buildTimelineMarkers(summary, scenarioYears, maxYears) {
		return [
			summary.firstDeficitYear,
			summary.firstShareSaleYear,
			summary.firstWealthDeclineYear,
			summary.depletionYear,
		]
			.filter(
				(year, index, values) =>
					year && year <= scenarioYears && values.indexOf(year) === index,
			)
			.map((year) => ({
				// 띠와 같은 규칙 - 그 해가 시작하는 자리(N-1).
				leftPct: toTimelinePercent(year - 1, maxYears),
			}));
	}

	function buildTimelineEventBadges(summary) {
		const badges = [];

		if (summary.firstDeficitYear) {
			badges.push(
				buildTimelineEventBadge(
					i18n.timelinePhaseDeficit,
					summary.firstDeficitYear,
					"sim-tint-deficit text-base-content",
				),
			);
		}

		if (summary.firstShareSaleYear) {
			badges.push(
				buildTimelineEventBadge(
					i18n.timelinePhaseDrawdown,
					summary.firstShareSaleYear,
					"sim-tint-drawdown text-base-content",
				),
			);
		}

		if (summary.firstWealthDeclineYear) {
			badges.push(
				buildTimelineEventBadge(
					i18n.timelinePhaseWealthDecline,
					summary.firstWealthDeclineYear,
					"sim-tint-decline text-base-content",
				),
			);
		}

		if (summary.depletionYear) {
			badges.push(
				buildTimelineEventBadge(
					i18n.summaryDepletionYear,
					summary.depletionYear,
					"sim-tint-depleted text-base-content",
				),
			);
		}

		if (!badges.length) {
			return `<span class="rounded-full sim-tint-stable px-2 py-1 text-base-content">${escapeHtml(i18n.summaryWithinHorizon)}</span>`;
		}

		return badges.join("");
	}

	function buildTimelineEventBadge(label, year, className) {
		// "적자 14년 후" 가 좁은 화면 + 큰 글꼴에서 "14 / 년" 으로 갈렸다(2026-10-02 S35) - 띄어쓰기에서만 줄을 바꾼다.
		return `<span class="rounded-full px-2 py-1 break-keep ${className}">${escapeHtml(label)} ${escapeHtml(formatYearOffset(year))}</span>`;
	}

	function resolveTimelineStage(record, previousRecord) {
		if (record.totalWealth <= 0) {
			return "depleted";
		}

		if (record.soldSharesForSpending > 0) {
			return "drawdown";
		}

		if (previousRecord && record.totalWealth < previousRecord.totalWealth) {
			return "wealthDecline";
		}

		if (record.annualGap < 0) {
			return "deficit";
		}

		return "stable";
	}

	function resolveTimelineStageClass(stage) {
		if (stage === "depleted") {
			return "bg-red-500";
		}

		if (stage === "drawdown") {
			return "bg-orange-400";
		}

		if (stage === "wealthDecline") {
			return "bg-yellow-400";
		}

		if (stage === "deficit") {
			return "bg-amber-400";
		}

		return "bg-emerald-400";
	}

	function toTimelinePercent(years, maxYears) {
		if (!maxYears) {
			return 0;
		}

		return (years * 100) / maxYears;
	}

	function formatCurrency(value) {
		const rounded = Math.round(Number(value || 0));
		const formatted = currencyFormatter.format(Math.abs(rounded));
		return rounded < 0 ? `-₩${formatted}` : `₩${formatted}`;
	}

	function formatInputPreview(value) {
		if (value === "" || value === null || value === undefined) {
			return "";
		}

		const number = Number(value);
		if (!Number.isFinite(number)) {
			return "";
		}

		return currencyFormatter.format(Math.round(number));
	}

	function formatCompactCurrency(value) {
		let abs = Math.abs(value || 0);
		const sign = Number(value || 0) < 0 ? "-" : "";
		// 단위를 고른 뒤 반올림하면 경계에서 한 단위 아래 표기가 남는다. 압축 표기는 자릿수를
		// 줄이려고 쓰는 것이라 그 목적을 정확히 어긴다 - 실측 2026-09-15: N 는
		// "₩10000만"(1 억이어야 한다), 999,999,999 는 "₩1000M"(1B) 으로 나갔다.
		// 공용 포맷터(stock-charts.compactNumber)와 서버(StockFormatUtil)는 이미 올린다.
		const promote = (unit, next, digits) => {
			if (
				abs >= unit &&
				abs < next &&
				Number((abs / unit).toFixed(digits)) >= next / unit
			) {
				abs = next;
			}
		};
		// 로케일과 무관하게 억/만 을 붙이면 영어 화면에도 한글 단위가 그대로 나온다(실측).
		const korean = (document.documentElement.lang || "").toLowerCase().startsWith("ko");
		if (korean) {
			promote(10000, 100000000, 0);
			if (abs >= 100000000) {
				return `${sign}₩${(abs / 100000000).toFixed(1)}억`;
			}
			if (abs >= 10000) {
				return `${sign}₩${(abs / 10000).toFixed(0)}만`;
			}
			return formatCurrency(value);
		}
		const trim = (v) => {
			const t = v.toFixed(1);
			return t.endsWith(".0") ? t.slice(0, -2) : t;
		};
		promote(1000, 1000000, 1);
		promote(1000000, 1000000000, 1);
		if (abs >= 1000000000) {
			return `${sign}₩${trim(abs / 1000000000)}B`;
		}
		if (abs >= 1000000) {
			return `${sign}₩${trim(abs / 1000000)}M`;
		}
		if (abs >= 1000) {
			return `${sign}₩${trim(abs / 1000)}K`;
		}
		return formatCurrency(value);
	}

	function formatSignedPercent(value) {
		// 방향은 **반올림한 뒤**의 수로 정한다. 0.004 에 + 를 붙이면 "+0.00%" 가 되어
		// 0 이 이득처럼 읽힌다(실측 2026-09-15: ko·en 양쪽 시나리오 배지 세 자리).
		const rounded = roundPercent(value);
		return `${rounded > 0 ? "+" : ""}${formatPercent(rounded)}`;
	}

	function buildScenarioConfigurationSegments(scenario) {
		return [
			`${i18n.fieldPrincipal} ${formatCompactCurrency(scenario.principal)}`,
			`${i18n.fieldCurrentPrice} ${formatCompactCurrency(scenario.currentPrice)}`,
			`${i18n.fieldDividendYield} ${formatPercent(scenario.dividendYieldPct)}`,
			`${i18n.fieldAnnualDividendGrowth} ${formatSignedPercent(scenario.annualDividendGrowthPct)}`,
			`${i18n.fieldAnnualPriceGrowth} ${formatSignedPercent(scenario.annualPriceGrowthPct)}`,
			`${i18n.fieldAnnualSpending} ${formatCompactCurrency(scenario.annualSpending)}`,
			`${i18n.fieldAnnualSpendingGrowth} ${formatSignedPercent(scenario.annualSpendingGrowthPct)}`,
		];
	}

	function buildScenarioConfigurationBadges(scenario) {
		return buildScenarioConfigurationSegments(scenario)
			.map(
				(segment) =>
					`<span class="rounded-full border border-base-300 bg-base-200/70 px-2 py-1${segment.includes("\u20a9") ? " amount-value" : ""}">${escapeHtml(segment)}</span>`,
			)
			.join("");
	}

	/**
	 * 해마다 다른 이름을 준다.
	 *
	 * 실측 2026-09-12: 이 표의 펼침 단추 42 개가 모두 "월별 상세 펼치기" 하나였다(고유 이름 1 종).
	 * 단추만 훑는 사용자에게는 42 개가 같은 것으로 들려 어느 해인지 고를 수 없다. 같은 화면의
	 * 자산 현황은 이미 계좌 이름을 실어 5 개가 5 종이다 - 그 규칙에 맞춘다.
	 */
	function yearlyToggleName(year, expanded) {
		var template = expanded ? i18n.yearlyToggleCloseNamed : i18n.yearlyToggleOpenNamed;
		if (!template) {
			return expanded ? i18n.yearlyToggleClose : i18n.yearlyToggleOpen;
		}
		return template.replace("{0}", String(year));
	}

	/** 단추가 여는 줄을 가리킬 수 있게 줄마다 고유한 id 를 준다. */
	function yearlyDetailRowId(year) {
		return "sustain-year-detail-" + String(year);
	}

	function formatYearOffset(year) {
		const choose = (globalThis as any).applyCountChoice;
		const template = typeof choose === "function" ? choose(i18n.summaryYearsLater, year || 0) : i18n.summaryYearsLater;
		return template.replace(
			"{0}",
			currencyFormatter.format(year || 0),
		);
	}

	function formatOptionalYear(year, emptyLabel) {
		return year ? formatYearOffset(year) : emptyLabel;
	}

	/**
	 * 화면에 적을 '버틴 해'. 문구와 따로 두어 시험에서 i18n 없이 부를 수 있게 한다.
	 *
	 * 넘쳐서 멈췄으면 끝까지 버틴 것이 아니다 - 입력한 기간을 그대로 적으면 거짓말이 된다.
	 * 실측 2026-09-15(소비 0 · 주가성장 0% · 배당성장 10% · 재투자 ON · 100년):
	 * 차트는 89년까지만 그리고 요약 카드 주석도 "숫자 표현 한계로 중단: 90년 후" 라고 적는데,
	 * 머리 숫자만 "100년+" 이었다. 시나리오 카드에는 그 주석조차 없어 바로잡을 길이 없었다.
	 * summary.sustainableYears 가 이미 세 경우를 다 가른다 - 고갈 / 넘침(overflowYear-1) / 끝까지.
	 */
	function sustainablePeriodFacts(summary, simulationYears) {
		// 고갈한 해는 '딱 그 해까지' 다 - 더 버텼을 수도 있다는 말(+)을 붙이면 안 된다.
		if (summary.depletionYear) {
			return { year: summary.depletionYear, orMore: false };
		}
		// 넘쳤든 끝까지 갔든 '적어도 그만큼' 이다.
		const year =
			Number.isFinite(summary.sustainableYears) && summary.sustainableYears
				? summary.sustainableYears
				: simulationYears;
		return { year, orMore: true };
	}

	function formatSustainablePeriod(summary, simulationYears) {
		const facts = sustainablePeriodFacts(summary, simulationYears);
		if (!facts.orMore) {
			return formatYearOffset(facts.year);
		}

		return i18n.summaryYearsOrMore.replace(
			"{0}",
			currencyFormatter.format(facts.year || 0),
		);
	}

	function formatDepletionValue(depletionYear) {
		if (!depletionYear) {
			return i18n.summaryNotDepleted;
		}

		return formatYearOffset(depletionYear);
	}

	/**
	 * 표시 자릿수로 **먼저 반올림**한 수. 0 이면 부호를 지운다.
	 *
	 * Intl.NumberFormat 은 반올림 결과가 0 이어도 원래 부호를 남긴다 - 실측 2026-09-15:
	 * format(-0.004) 도 format(-0) 도 "-0.00" 이다. toFixed 를 쓰는 형제 탭(복리)은
	 * 이미 '반올림한 뒤에 판정' 규칙을 쓰는데 이 탭만 빠져 있었다.
	 */
	function roundPercent(value) {
		const number = Number(value);
		const rounded = Number(
			(Number.isFinite(number) ? number : 0).toFixed(PERCENT_SCALE),
		);
		// -0 은 0 과 같다(=== 로 갈린다) - 0 을 돌려줘 부호를 없앤다.
		return rounded === 0 ? 0 : rounded;
	}

	function formatPercent(value) {
		return `${percentFormatter.format(roundPercent(value))}%`;
	}

	function formatCoveragePercent(value) {
		const number = Number(value);
		if (!Number.isFinite(number)) {
			return i18n.summaryNoSpending;
		}

		return formatPercent(number);
	}

	function formatShares(value) {
		return shareFormatter.format(value || 0);
	}

	function resolveYearlyRowClass(
		record,
		firstDeficitYear,
		firstWealthDeclineYear,
	) {
		if (record.totalWealth <= 0) {
			return "sim-tint-depleted";
		}

		if (record.soldSharesForSpending > 0) {
			return "sim-tint-drawdown";
		}

		if (firstWealthDeclineYear && record.year >= firstWealthDeclineYear) {
			return "sim-tint-decline";
		}

		if (firstDeficitYear && record.year >= firstDeficitYear) {
			return "sim-tint-deficit";
		}

		return "";
	}

	function escapeHtml(value) {
		return String(value || "")
			.replaceAll("&", "&amp;")
			.replaceAll("<", "&lt;")
			.replaceAll(">", "&gt;")
			.replaceAll('"', "&quot;")
			.replaceAll("'", "&#39;");
	}
})();

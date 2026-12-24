// 자산 현황 조각의 브라우저 동작: 계좌 상세 펼침 · 행 선택 합계(표 정렬은 clientTableSort.ts, 태그 툴팁은 공용 tooltip.jte).
//
// 2026-09-08 까지 assetStatus.jte 안의 인라인 <script> 였다(669 줄 - 이 모듈 인라인 스크립트 22 개 중 가장 큰
// 순수 JS 였다: JTE 식이 하나도 없어 파일로 뺄 수 있었다). 인라인일 때는 검사가 템플릿 문자열에서 함수를
// 오려 내어 돌렸고(inlineTemplateScript.mjs), 타입 검사는 전혀 없었다.
//
// 로딩: 조각이 <script type="module" src> 로 부른다. 모듈은 문서당 한 번만 실행되므로 첫 실행 때 초기화하고,
// 그 뒤 htmx 재스왑은 htmx:afterSettle 에서 다시 초기화한다. 초기화 함수들은 data-*-bound 표식으로 중복 결합을
// 막으므로 몇 번 불려도 안전하다(인라인 시절부터 그랬다).
//
// 타입은 느슨하다(any). 옮기면서 동작을 바꾸지 않는 것이 먼저라, 검사기가 요구하는 만큼만 붙였다.
export {};

(() => {
	const win: any = window;
	if (win.__assetStatusScriptAttached) {
		if (typeof win.initializeAssetStatus === "function") win.initializeAssetStatus();
		return;
	}
	win.__assetStatusScriptAttached = true;


    function toggleAssetStatusAccountDetail(button: HTMLElement, rowId: string) {
        var detailRow = document.getElementById(rowId);
        if (!button || !detailRow) {
            return;
        }

        var expanded = button.getAttribute('aria-expanded') === 'true';
        var nextExpanded = !expanded;
        button.setAttribute('aria-expanded', nextExpanded ? 'true' : 'false');
        detailRow.classList.toggle('hidden', !nextExpanded);

        var labelEl = button.querySelector<HTMLElement>('[data-label]');
        if (labelEl) {
            labelEl.textContent = nextExpanded
                ? button.dataset.collapseLabel!
                : button.dataset.expandLabel!;
        }

        // 버튼 이름에는 계좌가 들어 있다(줄마다 같은 글자였던 것을 2026-09-12 에 고쳤다).
        // 보이는 글자만 바꾸면 이름이 "보기" 에 머물러, 펼친 뒤에도 "보기" 라고 읽힌다.
        var nextAria = nextExpanded ? button.dataset.collapseAria : button.dataset.expandAria;
        if (nextAria) {
            button.setAttribute('aria-label', nextAria);
        }

        var iconEl = button.querySelector<HTMLElement>('[data-icon]');
        if (iconEl) {
            iconEl.textContent = nextExpanded ? '▲' : '▼';
        }
    }

    function initializeAssetStatusDetailToggles() {
        // 계좌 표의 "보유 종목 보기" 와 종목 표의 "보유 계좌 보기"(2026-09-17)가 같은 방식으로 여닫는다.
        var buttons = document.querySelectorAll<HTMLElement>('[data-account-detail-toggle], [data-stock-detail-toggle]');
        for (var i = 0; i < buttons.length; i++) {
            var button = buttons[i];
            if (button.dataset.detailToggleBound === 'true') {
                continue;
            }

            button.dataset.detailToggleBound = 'true';
            button.addEventListener('click', function(this: HTMLElement) {
                toggleAssetStatusAccountDetail(this, (this.dataset.accountDetailToggle || this.dataset.stockDetailToggle)!);
            });
        }
    }

    function formatAssetStatusMessage(template: string, value: string | number) {
        const choose = (globalThis as any).applyCountChoice;
        const picked = typeof value === 'number' && typeof choose === 'function' ? choose(String(template || ''), value) : String(template || '');
        return picked.replace('{0}', String(value));
    }

    function getAssetStatusLocale() {
        return document.documentElement.getAttribute('lang') || 'ko-KR';
    }

    function formatAssetStatusNumber(value: number, fractionDigits: number) {
        return new Intl.NumberFormat(getAssetStatusLocale(), {
            minimumFractionDigits: fractionDigits,
            maximumFractionDigits: fractionDigits
        }).format(value);
    }

    function formatAssetStatusSignedNumber(rawValue: number, fractionDigits: number) {
        // 부호는 보이는 자릿수로 반올림한 뒤에 정한다 - -0.03% 가 "(-0.0%)" 로 나왔다(0 에는 방향이 없다, 검토 지적 2026-10-29).
        var value = Number(rawValue.toFixed(fractionDigits));
        var absoluteValue = Math.abs(value);
        var formattedValue = formatAssetStatusNumber(absoluteValue, fractionDigits);

        if (value > 0) {
            return '+' + formattedValue;
        }

        if (value < 0) {
            return '-' + formattedValue;
        }

        return formatAssetStatusNumber(0, fractionDigits);
    }

    function setAssetStatusStockRowSelection(row: HTMLElement | null, selected: boolean) {
        if (!row) {
            return;
        }

        row.classList.toggle('asset-status-stock-row-selected', selected);
        row.setAttribute('aria-selected', selected ? 'true' : 'false');

    }

    function setAssetStatusAccountRowSelection(row: HTMLElement | null, selected: boolean) {
        if (!row) {
            return;
        }

        row.classList.toggle('asset-status-account-row-selected', selected);
        row.dataset.selected = selected ? 'true' : 'false';
        row.setAttribute('aria-selected', selected ? 'true' : 'false');

    }

    function updateAssetStatusAccountSelectionSummary(section: HTMLElement | null) {
        if (!section) {
            return;
        }

        var summary = section.querySelector<HTMLElement>('[data-asset-status-account-selection-summary]');
        var table = section.querySelector<HTMLTableElement>('[data-asset-status-account-table]');
        if (!summary || !table || !table.tBodies || table.tBodies.length === 0) {
            return;
        }

        var selectedRows = table!.tBodies[0].querySelectorAll<HTMLElement>('[data-account-selectable-row][data-selected="true"]');
        var selectedCount = selectedRows.length;
        var reveal = summary.closest<HTMLElement>('.selection-reveal');
        if (reveal) {
            reveal.classList.toggle('is-open', selectedCount > 0);
        } else {
            summary.classList.toggle('hidden', selectedCount === 0);
        }

        if (selectedCount === 0) {
            return;
        }

        var totalBuyAmount = 0;
        var totalEvaluationAmountValue = 0;
        var totalEvaluationProfitValue = 0;
        var totalPrincipalValue = 0;
        var totalPrincipalReturnValue = 0;
        var totalCombinedProfitValue = 0;

        for (var i = 0; i < selectedRows.length; i++) {
            var row = selectedRows[i];
            totalBuyAmount += Number(row.dataset.buyAmount || '0');
            totalEvaluationAmountValue += Number(row.dataset.evaluationAmount || '0');
            totalEvaluationProfitValue += Number(row.dataset.evaluationProfit || '0');
            totalPrincipalValue += Number(row.dataset.principal || '0');
            totalPrincipalReturnValue += Number(row.dataset.principalReturn || '0');
            totalCombinedProfitValue += Number(row.dataset.combinedProfit || '0');
        }

        var totalEvaluationAmount = Number(summary.dataset.totalEvaluationAmount || '0');
        var totalWeightValue = totalEvaluationAmount > 0
            ? (totalEvaluationAmountValue / totalEvaluationAmount) * 100
            : 0;
        var evaluationProfitRateValue = totalBuyAmount > 0
            ? (totalEvaluationProfitValue / totalBuyAmount) * 100
            : 0;
        var principalReturnRateValue = totalPrincipalValue > 0
            ? (totalPrincipalReturnValue / totalPrincipalValue) * 100
            : 0;

        var countLabel = summary.querySelector<HTMLElement>('[data-account-selection-count]');
        if (countLabel) {
            countLabel.textContent = formatAssetStatusMessage(summary.dataset.countTemplate!, selectedCount);
        }

        var accountWeightLabel = summary.querySelector<HTMLElement>('[data-account-selection-weight]');
        if (accountWeightLabel) {
            accountWeightLabel.textContent = formatAssetStatusNumber(totalWeightValue, 1) + '%';
        }

        var buyAmountLabel = summary.querySelector<HTMLElement>('[data-account-selection-buy-amount]');
        if (buyAmountLabel) {
            buyAmountLabel.textContent = formatAssetStatusNumber(totalBuyAmount, 0);
        }

        var evaluationAmountLabel = summary.querySelector<HTMLElement>('[data-account-selection-evaluation-amount]');
        if (evaluationAmountLabel) {
            evaluationAmountLabel.textContent = formatAssetStatusNumber(totalEvaluationAmountValue, 0);
        }

        var evaluationProfitLabel = summary.querySelector<HTMLElement>('[data-account-selection-evaluation-profit]');
        if (evaluationProfitLabel) {
            evaluationProfitLabel.textContent = formatAssetStatusSignedNumber(totalEvaluationProfitValue, 0);
            evaluationProfitLabel.classList.toggle('text-profit', Math.round(totalEvaluationProfitValue) > 0);
            evaluationProfitLabel.classList.toggle('text-loss', Math.round(totalEvaluationProfitValue) < 0);
        }

        var evaluationProfitRateLabel = summary.querySelector<HTMLElement>('[data-account-selection-profit-rate]');
        if (evaluationProfitRateLabel) {
            evaluationProfitRateLabel.textContent = '(' + formatAssetStatusSignedNumber(evaluationProfitRateValue, 1) + '%)';
            evaluationProfitRateLabel.classList.toggle('text-profit', Math.round(totalEvaluationProfitValue) > 0);
            evaluationProfitRateLabel.classList.toggle('text-loss', Math.round(totalEvaluationProfitValue) < 0);
        }

        var principalLabelEl = summary.querySelector<HTMLElement>('[data-account-selection-principal]');
        if (principalLabelEl) {
            principalLabelEl.textContent = formatAssetStatusNumber(totalPrincipalValue, 0);
        }

        var combinedProfitLabelEl = summary.querySelector<HTMLElement>('[data-account-selection-combined-profit]');
        if (combinedProfitLabelEl) {
            combinedProfitLabelEl.textContent = formatAssetStatusSignedNumber(totalCombinedProfitValue, 0);
            combinedProfitLabelEl.classList.toggle('text-profit', Math.round(totalCombinedProfitValue) > 0);
            combinedProfitLabelEl.classList.toggle('text-loss', Math.round(totalCombinedProfitValue) < 0);
        }

        var principalReturnLabelEl = summary.querySelector<HTMLElement>('[data-account-selection-principal-return]');
        if (principalReturnLabelEl) {
            principalReturnLabelEl.textContent = formatAssetStatusSignedNumber(totalPrincipalReturnValue, 0);
            principalReturnLabelEl.classList.toggle('text-profit', Math.round(totalPrincipalReturnValue) > 0);
            principalReturnLabelEl.classList.toggle('text-loss', Math.round(totalPrincipalReturnValue) < 0);
        }

        var principalReturnRateLabel = summary.querySelector<HTMLElement>('[data-account-selection-principal-return-rate]');
        if (principalReturnRateLabel) {
            principalReturnRateLabel.textContent = '(' + formatAssetStatusSignedNumber(principalReturnRateValue, 1) + '%)';
            principalReturnRateLabel.classList.toggle('text-profit', Math.round(totalPrincipalReturnValue) > 0);
            principalReturnRateLabel.classList.toggle('text-loss', Math.round(totalPrincipalReturnValue) < 0);
        }
    }

    function updateAssetStatusStockSelectionSummary(section: HTMLElement | null) {
        if (!section) {
            return;
        }

        var summary = section.querySelector<HTMLElement>('[data-asset-status-stock-selection-summary]');
        var table = section.querySelector<HTMLTableElement>('[data-asset-status-stock-table]');
        if (!summary || !table || !table.tBodies || table.tBodies.length === 0) {
            return;
        }

        var selectedRows = table!.tBodies[0].querySelectorAll<HTMLElement>('[data-stock-selectable-row][aria-selected="true"]');
        var selectedCount = selectedRows.length;
        var reveal = summary.closest<HTMLElement>('.selection-reveal');
        if (reveal) {
            reveal.classList.toggle('is-open', selectedCount > 0);
        } else {
            summary.classList.toggle('hidden', selectedCount === 0);
        }

        if (selectedCount === 0) {
            return;
        }

        var totalBuyAmount = 0;
        var totalEvaluationAmountValue = 0;
        var totalEvaluationProfitValue = 0;
        var totalRealizedProfitValue = 0;
        var totalDividendValue = 0;
        var totalCombinedProfitValue = 0;

        for (var i = 0; i < selectedRows.length; i++) {
            var row = selectedRows[i];
            totalBuyAmount += Number(row.dataset.buyAmount || '0');
            totalEvaluationAmountValue += Number(row.dataset.evaluationAmount || '0');
            totalEvaluationProfitValue += Number(row.dataset.evaluationProfit || '0');
            totalRealizedProfitValue += Number(row.dataset.realizedProfit || '0');
            totalDividendValue += Number(row.dataset.dividendTotal || '0');
            totalCombinedProfitValue += Number(row.dataset.combinedProfit || '0');
        }

        var totalEvaluationAmount = Number(summary.dataset.totalEvaluationAmount || '0');
        var totalWeightValue = totalEvaluationAmount > 0
            ? (totalEvaluationAmountValue / totalEvaluationAmount) * 100
            : 0;
        var profitRateValue = totalBuyAmount > 0
            ? (totalEvaluationProfitValue / totalBuyAmount) * 100
            : 0;

        var countLabel = summary.querySelector<HTMLElement>('[data-selection-count]');
        if (countLabel) {
            countLabel.textContent = formatAssetStatusMessage(summary.dataset.countTemplate!, selectedCount);
        }

        var buyAmountLabel = summary.querySelector<HTMLElement>('[data-selection-buy-amount]');
        if (buyAmountLabel) {
            buyAmountLabel.textContent = formatAssetStatusNumber(totalBuyAmount, 0);
        }

        var evaluationAmountLabel = summary.querySelector<HTMLElement>('[data-selection-evaluation-amount]');
        if (evaluationAmountLabel) {
            evaluationAmountLabel.textContent = formatAssetStatusNumber(totalEvaluationAmountValue, 0);
        }

        var evaluationProfitLabel = summary.querySelector<HTMLElement>('[data-selection-evaluation-profit]');
        if (evaluationProfitLabel) {
            evaluationProfitLabel.textContent = formatAssetStatusSignedNumber(totalEvaluationProfitValue, 0);
            evaluationProfitLabel.classList.toggle('text-profit', Math.round(totalEvaluationProfitValue) > 0);
            evaluationProfitLabel.classList.toggle('text-loss', Math.round(totalEvaluationProfitValue) < 0);
        }

        var profitRateLabel = summary.querySelector<HTMLElement>('[data-selection-profit-rate]');
        if (profitRateLabel) {
            profitRateLabel.textContent = '(' + formatAssetStatusSignedNumber(profitRateValue, 1) + '%)';
            profitRateLabel.classList.toggle('text-profit', Math.round(totalEvaluationProfitValue) > 0);
            profitRateLabel.classList.toggle('text-loss', Math.round(totalEvaluationProfitValue) < 0);
        }

        // 실현손익 · 합산 손익은 부호가 뜻이다. 0 에는 방향이 없어 색을 빼고 부호도 붙이지 않는다(formatAssetStatusSignedNumber).
        var signedSummaries: Array<[string, number]> = [
            ['[data-selection-realized-profit]', totalRealizedProfitValue],
            ['[data-selection-combined-profit]', totalCombinedProfitValue],
        ];
        for (var s = 0; s < signedSummaries.length; s++) {
            var signedLabel = summary.querySelector<HTMLElement>(signedSummaries[s][0]);
            var signedValue = signedSummaries[s][1];
            if (signedLabel) {
                signedLabel.textContent = formatAssetStatusSignedNumber(signedValue, 0);
                signedLabel.classList.toggle('text-profit', signedValue > 0);
                signedLabel.classList.toggle('text-loss', signedValue < 0);
            }
        }

        var dividendLabel = summary.querySelector<HTMLElement>('[data-selection-dividend-total]');
        if (dividendLabel) {
            dividendLabel.textContent = formatAssetStatusNumber(totalDividendValue, 0);
        }

        var weightLabel = summary.querySelector<HTMLElement>('[data-selection-weight]');
        if (weightLabel) {
            weightLabel.textContent = formatAssetStatusNumber(totalWeightValue, 1) + '%';
        }
    }

    function initializeAssetStatusStockSelection() {
        var sections = document.querySelectorAll<HTMLElement>('[data-asset-status-stock-section]');
        for (var i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (section.dataset.selectionInitialized === 'true') {
                continue;
            }

            var table = section.querySelector<HTMLTableElement>('[data-asset-status-stock-table]');
            if (!table || !table.tBodies || table.tBodies.length === 0) {
                continue;
            }

            section.dataset.selectionInitialized = 'true';

            var rows = table.tBodies[0].querySelectorAll<HTMLElement>('[data-stock-selectable-row]');
            for (var j = 0; j < rows.length; j++) {
                var row = rows[j];

                row.addEventListener('click', function(this: HTMLElement, event: MouseEvent) {
                    if (event.target && (event.target as Element).closest('button, a, input, label, select, textarea')) {
                        return;
                    }

                    var isSelected = this.getAttribute('aria-selected') === 'true';
                    setAssetStatusStockRowSelection(this, !isSelected);
                    updateAssetStatusStockSelectionSummary(section);
                });

                row.addEventListener('keydown', function(this: HTMLElement, event: KeyboardEvent) {
                    if (event.target && (event.target as Element).closest('button, a, input, label, select, textarea')) {
                        return;
                    }

                    if (event.key !== 'Enter' && event.key !== ' ') {
                        return;
                    }

                    event.preventDefault();
                    var isSelected = this.getAttribute('aria-selected') === 'true';
                    setAssetStatusStockRowSelection(this, !isSelected);
                    updateAssetStatusStockSelectionSummary(section);
                });

            }

            var clearButton = section.querySelector<HTMLElement>('[data-selection-clear]');
            if (clearButton) {
                clearButton.addEventListener('click', function(this: HTMLElement) {
                    var selectedRows = table!.tBodies[0].querySelectorAll<HTMLElement>('[data-stock-selectable-row][aria-selected="true"]');
                    for (var k = 0; k < selectedRows.length; k++) {
                        setAssetStatusStockRowSelection(selectedRows[k], false);
                    }

                    updateAssetStatusStockSelectionSummary(section);
                });
            }

            updateAssetStatusStockSelectionSummary(section);
        }
    }

    function initializeAssetStatusAccountSelection() {
        var sections = document.querySelectorAll<HTMLElement>('[data-asset-status-account-section]');
        for (var i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (section.dataset.accountSelectionInitialized === 'true') {
                continue;
            }

            var table = section.querySelector<HTMLTableElement>('[data-asset-status-account-table]');
            if (!table || !table.tBodies || table.tBodies.length === 0) {
                continue;
            }

            section.dataset.accountSelectionInitialized = 'true';

            var rows = table.tBodies[0].querySelectorAll<HTMLElement>('[data-account-selectable-row]');
            for (var j = 0; j < rows.length; j++) {
                var row = rows[j];

                row.addEventListener('click', function(this: HTMLElement, event: MouseEvent) {
                    if (event.target && (event.target as Element).closest('button, a, input, label, select, textarea')) {
                        return;
                    }

                    var isSelected = this.dataset.selected === 'true';
                    setAssetStatusAccountRowSelection(this, !isSelected);
                    updateAssetStatusAccountSelectionSummary(section);
                });

                // 같은 화면의 종목 표는 Enter/Space 로 선택되는데 계좌 표는 클릭 전용이었다
                // (실측: 계좌 행은 focus() 조차 걸리지 않아 키보드로는 선택 자체가 불가능).
                row.addEventListener('keydown', function(this: HTMLElement, event: KeyboardEvent) {
                    if (event.target && (event.target as Element).closest('button, a, input, label, select, textarea')) {
                        return;
                    }

                    if (event.key !== 'Enter' && event.key !== ' ') {
                        return;
                    }

                    event.preventDefault();
                    var isSelected = this.dataset.selected === 'true';
                    setAssetStatusAccountRowSelection(this, !isSelected);
                    updateAssetStatusAccountSelectionSummary(section);
                });

            }

            var clearButton = section.querySelector<HTMLElement>('[data-account-selection-clear]');
            if (clearButton) {
                clearButton.addEventListener('click', function(this: HTMLElement) {
                    var selectedRows = table!.tBodies[0].querySelectorAll<HTMLElement>('[data-account-selectable-row][data-selected="true"]');
                    for (var k = 0; k < selectedRows.length; k++) {
                        setAssetStatusAccountRowSelection(selectedRows[k], false);
                    }

                    updateAssetStatusAccountSelectionSummary(section);
                });
            }

            updateAssetStatusAccountSelectionSummary(section);
        }
    }

    function initializeAssetStatus() {
        initializeAssetStatusDetailToggles();
        // 표 정렬은 stockLayout 이 싣는 공용 정렬기(clientTableSort.ts) - 줄의 data-* 값, 같으면 계좌 · 종목 이름 순.
        if (win.StockClientTableSort) win.StockClientTableSort.initialize({ tableSelector: "[data-sortable-table]", rowSelector: "[data-sortable-row]", tieBreakKeys: ["account", "stockName"] });
        initializeAssetStatusAccountSelection();
        initializeAssetStatusStockSelection();
    }

    win.initializeAssetStatus = initializeAssetStatus;
    document.addEventListener("htmx:afterSettle", initializeAssetStatus);
    initializeAssetStatus();
})();

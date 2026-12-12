import { putJson } from "../fetchClient.js";
import { handleApiError } from "../errorHandler.js";

// 화면이 필터로 일부 종목만 보여 줄 때, 보이는 것만 끌어 옮긴 결과를 <b>전체 순서</b>에 다시 끼워 넣는다.
//
// 보이지 않는 종목은 원래 자리를 지키고, 보이는 자리에는 재정렬된 순서가 차례로 들어간다. 이 계산이 틀리면
// 저장되는 순서에서 종목이 조용히 사라지거나 중복된다 - 화면은 저장에 성공했다고만 말한다.
//
// allSymbols 가 비어 있으면(전체 목록을 모르면) 보이는 순서를 그대로 쓴다.
function mergeVisibleOrderIntoAll(
	allSymbols: string[],
	visibleSymbols: string[],
): string[] {
	if (allSymbols.length === 0) {
		return visibleSymbols;
	}

	const visibleSet = new Set(visibleSymbols);
	let visibleIndex = 0;
	const requestSymbols: string[] = [];

	for (const symbol of allSymbols) {
		if (visibleSet.has(symbol)) {
			if (visibleIndex < visibleSymbols.length) {
				requestSymbols.push(visibleSymbols[visibleIndex++]);
			}
		} else {
			requestSymbols.push(symbol);
		}
	}

	for (; visibleIndex < visibleSymbols.length; visibleIndex += 1) {
		requestSymbols.push(visibleSymbols[visibleIndex]);
	}

	return requestSymbols;
}

// 브라우저에서는 쓰이지 않는다. 검증용으로만 읽는다(stockSimulator 와 같은 방식).
(globalThis as any).__monthlyDividendProfileOrderInternals = {
	mergeVisibleOrderIntoAll,
};

(() => {
	// 시뮬레이터 비교표는 좁히기 · 정렬 때 구역만 바꿔 끼운다(2026-10-13) - 새로 들어온 목록도 잇는다. 이미 이은 목록은
	// initializeProfileOrderList 가 건너뛴다.
	const initializeAll = () => {
		document
			.querySelectorAll<HTMLTableSectionElement>("[data-profile-order-list]")
			.forEach((list) => initializeProfileOrderList(list));
	};

	initializeAll();
	document.addEventListener("htmx:afterSettle", initializeAll);

	function initializeProfileOrderList(list: HTMLTableSectionElement) {
		if (list.dataset.initialized === "true") {
			return;
		}

		list.dataset.initialized = "true";
		const orderList = list;
		const status = resolveStatusElement(orderList.dataset.profileOrderStatusId);
		const reorderEnabled = orderList.dataset.profileReorderEnabled === "true";
		if (!reorderEnabled) {
			return;
		}

		const orderEndpoint = orderList.dataset.profileOrderEndpoint;
		const successMessage =
			orderList.dataset.successMessage || "표시 순서를 저장했습니다.";
		const fallbackErrorMessage =
			orderList.dataset.fallbackErrorMessage ||
			"표시 순서를 저장하지 못했습니다. 다시 시도해 주세요.";
		const rowSelector =
			orderList.dataset.profileOrderRowSelector || "tr[data-profile-order-row]";
		const handleSelector = orderList.dataset.profileOrderHandleSelector || "";
		let currentAllSymbols = parseSymbols(
			orderList.dataset.profileOrderAllSymbols,
		);

		if (!orderEndpoint) {
			return;
		}

		let draggedRow: HTMLTableRowElement | null = null;
		let armedHandleRow: HTMLTableRowElement | null = null;
		let originalVisibleOrder: string[] = [];
		// 끌기 전 줄 차례 그대로(순서 대상 아닌 줄 포함) - 저장 실패 때 되돌린다.
		let originalChildren: Element[] = [];
		let saving = false;

		if (currentAllSymbols.length === 0) {
			currentAllSymbols = collectSymbols();
		}

		renderDisplayOrderValues();

		orderList.addEventListener("pointerdown", (event) => {
			armedHandleRow = findHandleRow(event.target);
		});

		orderList.addEventListener("dragstart", (event) => {
			if (saving) {
				event.preventDefault();
				return;
			}

			const row = findDragStartRow(event.target);
			if (!row) {
				armedHandleRow = null;
				event.preventDefault();
				return;
			}

			draggedRow = row;
			originalVisibleOrder = collectSymbols();
			originalChildren = Array.from(orderList.children);
			row.classList.add("opacity-50");

			if (event.dataTransfer) {
				event.dataTransfer.effectAllowed = "move";
				event.dataTransfer.setData("text/plain", row.dataset.symbol || "");
			}
		});

		orderList.addEventListener("dragover", (event) => {
			if (!draggedRow || saving) {
				return;
			}

			event.preventDefault();
			const targetRow = findDropTargetRow(event.target);
			if (!targetRow || targetRow === draggedRow) {
				return;
			}

			const rect = targetRow.getBoundingClientRect();
			const shouldInsertBefore = event.clientY < rect.top + rect.height / 2;
			const nextSibling = shouldInsertBefore
				? targetRow
				: targetRow.nextElementSibling;

			if (nextSibling !== draggedRow) {
				if (nextSibling instanceof Element) {
					nextSibling.before(draggedRow);
				} else {
					orderList.appendChild(draggedRow);
				}
				renderDisplayOrderValues(collectSymbols());
			}
		});

		orderList.addEventListener("drop", (event) => {
			if (!draggedRow) {
				return;
			}

			armedHandleRow = null;
			event.preventDefault();
		});

		orderList.addEventListener("dragend", async () => {
			const currentDraggedRow = draggedRow;
			draggedRow = null;
			armedHandleRow = null;

			if (!currentDraggedRow) {
				return;
			}

			currentDraggedRow.classList.remove("opacity-50");
			const currentVisibleOrder = collectSymbols();
			if (arraysEqual(originalVisibleOrder, currentVisibleOrder)) {
				renderDisplayOrderValues();
				return;
			}

			saving = true;
			const requestSymbols = buildRequestSymbols(currentVisibleOrder);
			try {
				await putJson(orderEndpoint, { symbols: requestSymbols });
				currentAllSymbols = requestSymbols;
				renderDisplayOrderValues();
				showStatus("success", successMessage);
			} catch (error) {
				// 순서 대상 줄만 뒤로 붙이면 data-profile-order-row="false" 줄과 섞여 화면이 서버와 달라졌다(검토 지적 2026-10-29) - 통째로 되돌린다.
				originalChildren.forEach((node) => orderList.appendChild(node));
				renderDisplayOrderValues();
				handleApiError(error, {
					onDisplayableMessage: (message) => showStatus("error", message),
					onNonDisplayable: () => showStatus("error", fallbackErrorMessage),
				});
			} finally {
				saving = false;
			}
		});

		function findDragStartRow(
			target: EventTarget | null,
		): HTMLTableRowElement | null {
			if (!(target instanceof HTMLElement)) {
				return null;
			}

			if (handleSelector) {
				const row = target.closest(rowSelector);
				if (!(row instanceof HTMLTableRowElement)) {
					return null;
				}

				return armedHandleRow === row ? row : null;
			}

			const row = target.closest(rowSelector);
			return row instanceof HTMLTableRowElement ? row : null;
		}

		function findHandleRow(
			target: EventTarget | null,
		): HTMLTableRowElement | null {
			if (!(target instanceof HTMLElement) || !handleSelector) {
				return null;
			}

			const handle = target.closest(handleSelector);
			if (!handle) {
				return null;
			}

			const row = handle.closest(rowSelector);
			return row instanceof HTMLTableRowElement ? row : null;
		}

		function findDropTargetRow(
			target: EventTarget | null,
		): HTMLTableRowElement | null {
			if (!(target instanceof HTMLElement)) {
				return null;
			}

			const row = target.closest(rowSelector);
			return row instanceof HTMLTableRowElement ? row : null;
		}

		function collectRows(): HTMLTableRowElement[] {
			return Array.from(
				orderList.querySelectorAll<HTMLTableRowElement>(rowSelector),
			);
		}

		function collectSymbols(): string[] {
			return collectRows()
				.map((row) => row.dataset.symbol || "")
				.filter((symbol) => symbol.length > 0);
		}

		function buildRequestSymbols(visibleSymbols: string[]) {
			return mergeVisibleOrderIntoAll(currentAllSymbols, visibleSymbols);
		}


		function renderDisplayOrderValues(previewVisibleSymbols?: string[]) {
			const previewAllSymbols = previewVisibleSymbols
				? buildRequestSymbols(previewVisibleSymbols)
				: currentAllSymbols;
			const orderBySymbol = new Map(
				previewAllSymbols.map((symbol, index) => [symbol, index + 1]),
			);

			collectRows().forEach((row, index) => {
				const valueEl = row.querySelector<HTMLElement>(
					"[data-profile-order-value]",
				);
				if (!valueEl) {
					return;
				}

				const symbol = row.dataset.symbol || "";
				valueEl.textContent = String(orderBySymbol.get(symbol) || index + 1);
			});
		}

		function showStatus(type: "success" | "error", message: string) {
			if (!status) {
				if (type === "error") {
					alert(message);
				}
				return;
			}

			// 상태 칸에는 서버가 그려 둔 공용 안내 상자(_components/alert) 둘이 숨어 있다 - 맞는 쪽만 보이고 글을 채운다
			status.classList.remove("hidden");
			status.querySelectorAll<HTMLElement>("[data-alert]").forEach((box) => {
				box.hidden = box.dataset.alert !== `profile-order-${type}`;
				const text = box.querySelector("[data-alert-text]");
				if (!box.hidden && text) {
					text.textContent = message;
				}
			});
		}
	}

	function parseSymbols(rawValue: string | undefined): string[] {
		if (!rawValue) {
			return [];
		}

		return rawValue
			.split(",")
			.map((symbol) => symbol.trim())
			.filter((symbol) => symbol.length > 0);
	}

	function arraysEqual(left: string[], right: string[]) {
		if (left.length !== right.length) {
			return false;
		}

		return left.every((value, index) => value === right[index]);
	}

	function resolveStatusElement(
		statusId: string | undefined,
	): HTMLDivElement | null {
		if (!statusId) {
			return null;
		}

		const found = document.getElementById(statusId);
		return found instanceof HTMLDivElement ? found : null;
	}
})();

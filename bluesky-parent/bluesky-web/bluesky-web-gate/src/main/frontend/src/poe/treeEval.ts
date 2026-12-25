// 트리 계산 결과 상자 — PoE1 · PoE2 트리 공용. 직전 계산과의 증감을 값 옆에 붙이고, 트리가 바뀌면 낡았다고 알린다.
//   id = 상자 이름 머리: <id>Panel · <id>Body(템플릿) · <id>Stale(여기서 만든다)
(function () {
	/** 화면에 적힌 값 → 수("3,990,432" · "1.76" · "+20%"). 줄여 적은 값("1.20M")은 칸의 data-value(원래 값)로. */
	function evalNumber(raw: string | undefined, text: string): number | null {
		const s = /^[+-]?[\d,]+(\.\d+)?%?$/.test(text) ? text.replace(/[,%]/g, "") : raw || "";
		return s === "" || !Number.isFinite(Number(s)) ? null : Number(s);
	}
	/** 증감 글 — 100 이상은 정수, 아래는 소수 한 자리까지. 0 으로 보일 차이는 없는 것으로 친다. */
	function evalDelta(diff: number): string {
		const shown = Math.abs(diff).toLocaleString("en-US", { maximumFractionDigits: Math.abs(diff) >= 100 ? 0 : 1 });
		return shown === "0" ? "" : (diff > 0 ? "▲+" : "▼") + shown;
	}
	(window as any).poeTreeEval = (id: string, korean: boolean) => {
		let last = new Map<string, number>();
		let signature: string | null = null; // 이 결과를 잰 트리
		const stale = (on: boolean) => {
			const panel = document.getElementById(id + "Panel");
			const body = document.getElementById(id + "Body");
			if (!panel || !body) return;
			const existing = document.getElementById(id + "Stale");
			const show = on && !panel.classList.contains("hidden");
			body.classList.toggle("opacity-50", show);
			if (!show) existing?.remove();
			else if (!existing) {
				const badge = document.createElement("div");
				badge.id = id + "Stale";
				badge.className = "px-2 py-1 text-2xs font-mono text-warning border-b border-warning/40 bg-warning/10";
				badge.textContent = korean ? "트리가 바뀌었습니다 — 다시 계산하세요" : "Tree changed — recalculate";
				body.parentElement?.insertBefore(badge, body);
			}
		};
		return {
			stale,
			/** 지금 트리가 잰 트리와 다르면 낡음 표시(값은 남겨 비교할 수 있게). */
			check: (now: string) => { if (signature !== null) stale(signature !== now); },
			/** 새 결과가 왔다 — asked = 보낼 때의 트리, cells = [이름, 값 칸]. */
			done: (asked: string, cells: [string, HTMLElement | undefined][]) => {
				const current = new Map<string, number>();
				for (const [label, el] of cells) {
					const value = el ? evalNumber(el.dataset.value, (el.textContent || "").trim()) : null;
					if (!label || !el || value === null) continue;
					current.set(label, value);
					const text = last.has(label) ? evalDelta(value - last.get(label)!) : "";
					if (!text) continue;
					const delta = document.createElement("span");
					delta.className = "ml-1 text-2xs font-mono " + (text[0] === "▲" ? "text-success" : "text-error");
					delta.textContent = text;
					el.appendChild(delta);
				}
				if (current.size) last = current;
				signature = asked;
				stale(false);
			},
		};
	};
})();

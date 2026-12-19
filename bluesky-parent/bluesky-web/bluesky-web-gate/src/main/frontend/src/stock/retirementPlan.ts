// 은퇴 계획의 금액 입력 칸 미리보기. 자릿수를 잘못 세지 않게 쉼표 찍은 값을 칸 옆([data-won-preview="칸 id"])에 보인다.
(() => {
	const form = document.querySelector<HTMLFormElement>("[data-retirement-form]");
	if (!form) return;
	const format = new Intl.NumberFormat(document.documentElement.lang || "ko-KR");

	function render(preview: HTMLElement) {
		const input = document.getElementById(preview.dataset.wonPreview ?? "") as HTMLInputElement | null;
		preview.textContent = input?.value ? format.format(Number(input.value)) : "";
	}

	const previews = form.querySelectorAll<HTMLElement>("[data-won-preview]");
	previews.forEach(render);
	form.addEventListener("input", () => previews.forEach(render));
})();

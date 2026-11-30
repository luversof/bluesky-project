// 망복사(UDP-6625): 이 망 서버가 서명한 표 · 내용(admin/netcopySend)을 브라우저가 받는 망 DMT2 에 직접 보내고(망끼리 서버는 서로 닿지 않는다),
// 받는 망이 돌려준 결과를 이 망 서버(/admin/netcopy/render)에 넘겨 화면으로 그린다. 받는 망은 서명만 확인하고 로그인을 따지지 않는다.
document.addEventListener('htmx:afterSettle', (event) => {
	const box = event.detail.elt && event.detail.elt.querySelector('[data-netcopy-send]');
	if (!box || box.dataset.started) {
		return;
	}
	box.dataset.started = 'true';
	const payload = JSON.parse(box.querySelector('script[type="application/json"]').textContent);
	const render = (values) => htmx.ajax('POST', '/admin/netcopy/render', {
		target: '#netcopyPanel',
		values: Object.assign({ target: box.dataset.target, apply: box.dataset.apply, menus: box.dataset.menus }, values)
	});
	fetch(box.dataset.url + '/netcopy/api/settings/' + (box.dataset.apply === 'true' ? 'apply' : 'check'), {
		method: 'POST',
		headers: { 'Content-Type': 'application/json', 'X-Netcopy-Source': box.dataset.source },
		body: JSON.stringify({ ticket: payload.ticket, bundle: payload.bundle })
	})
		.then((response) => response.text().then((text) => (response.ok ? render({ result: text }) : render({ error: response.status + ' ' + text }))))
		.catch((error) => render({ error: String(error) }));
});

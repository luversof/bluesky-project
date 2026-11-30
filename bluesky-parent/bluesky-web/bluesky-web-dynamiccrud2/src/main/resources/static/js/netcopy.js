// 망복사(UDP-6625 설정 · 6626 데이터): 이 망 서버가 서명한 표 · 내용(admin/netcopySend)을 브라우저가 받는 망 DMT2 에 직접 보내고(망끼리 서버는
// 서로 닿지 않는다), 받는 망이 돌려준 결과를 이 망 서버(render 주소)에 넘겨 화면으로 그린다. 받는 망은 서명만 확인하고 로그인을 따지지 않는다.
// 레이어(#netcopyPanel)에서 찾는다 - 사용 화면은 단추가 레이어 밖이라 event.detail.elt 가 단추다(rc 시험 11-30)
document.addEventListener('htmx:afterSettle', () => {
	const box = document.querySelector('#netcopyPanel [data-netcopy-send]');
	if (!box || box.dataset.started) {
		return;
	}
	box.dataset.started = 'true';
	const payload = JSON.parse(box.querySelector('script[type="application/json"]').textContent);
	const render = (values) => htmx.ajax('POST', payload.render.url, {
		target: '#netcopyPanel',
		values: Object.assign({}, payload.render.values, values)
	});
	fetch(payload.url + '/netcopy/api/' + payload.kind + '/' + (payload.apply ? 'apply' : 'check'), {
		method: 'POST',
		headers: { 'Content-Type': 'application/json', 'X-Netcopy-Source': payload.source },
		body: JSON.stringify({ ticket: payload.ticket, bundle: payload.bundle })
	})
		.then((response) => response.text().then((text) => (response.ok ? render({ result: text }) : render({ error: response.status + ' ' + text }))))
		.catch((error) => render({ error: String(error) }));
});

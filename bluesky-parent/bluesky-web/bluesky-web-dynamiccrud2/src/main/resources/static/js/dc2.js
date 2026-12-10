// dynamiccrud2 전용 UI 동작. 공통 동작은 js/ui.js(bluesky-web-ui 복사본)에 있다 - 둘 다 layout 이 싣는다.

// .textarea-autogrow: CSS field-sizing 을 모르는 브라우저(Firefox · Safari)만 입력할 때 높이를 내용에 맞춘다(최대 높이는 CSS)
if (!CSS.supports('field-sizing', 'content')) {
  const fit = (area) => {
    area.style.height = 'auto';
    area.style.height = area.scrollHeight + 2 + 'px';
  };
  document.addEventListener('input', (event) => {
    if (event.target.matches?.('.textarea-autogrow')) fit(event.target);
  });
  const fitAll = () => document.querySelectorAll('.textarea-autogrow').forEach(fit);
  fitAll();
  document.addEventListener('htmx:afterSwap', fitAll);
}

// 테이블 필드 관리 칸 묶음 탭([data-field-tab], admin/table): 고른 묶음의 칸만 보인다(CSS). 고른 탭은 이 브라우저에 기억
(() => {
  const KEY = 'dmt-field-tab';
  const select = (box, tab) => {
    box.dataset.fieldTab = tab;
    box.querySelectorAll('[data-field-tab-btn]').forEach((button) => {
      const on = button.dataset.fieldTabBtn === tab;
      button.classList.toggle('tab-active', on);
      button.setAttribute('aria-selected', String(on));
    });
  };
  document.querySelectorAll('[data-field-tab]').forEach((box) => {
    try {
      const saved = localStorage.getItem(KEY);
      if (saved && box.querySelector(`[data-field-tab-btn="${saved}"]`)) select(box, saved);
    } catch (e) {
      /* 저장소를 못 쓰면 처음 탭 */
    }
  });
  document.addEventListener('click', (event) => {
    const button = event.target.closest('[data-field-tab-btn]');
    if (!button) return;
    select(button.closest('[data-field-tab]'), button.dataset.fieldTabBtn);
    try {
      localStorage.setItem(KEY, button.dataset.fieldTabBtn);
    } catch (e) {
      /* 기억만 못 할 뿐 */
    }
  });
})();

// 바뀐 칸 표시 · 저장 단추([data-dirty-form] - 테이블 필드 관리 · 메뉴 관리의 기본 정보 · 조회 목록 열 구성 · 검색 설정, 사용자 요청 12-02):
// 바뀐 것이 있을 때만 저장 단추([data-dirty-save] - 폼 안, 또는 form 속성으로 묶인 밖)를 켜고, 처음 값과 다른 칸(새로 생긴 칸 포함)에
// is-dirty(테두리 · 번지는 빛). 바뀜은 보낼 내용 전체(FormData)를 처음과 비교해 칸 추가 · 삭제 · 순서 바꾸기도 잡는다. 숨은 탭에 바뀐 칸이
// 있으면 그 탭에 점. [data-dirty-rows] 폼은 보낼 때 바뀌지 않은 줄(f.{번호}.)을 뺀다. 저장하지 않고 떠나면 브라우저가 묻는다.
// 폼 밖 칸은 form 속성으로 묶여 있어 이벤트는 문서에서 듣는다
(() => {
  const forms = new Set();
  const snapshot = (form) => new URLSearchParams(new FormData(form)).toString();
  const valueOf = (el) => (el.type === 'checkbox' || el.type === 'radio' ? el.checked : el.value);
  const visible = (form) => [...form.elements].filter((el) => el.name && el.type !== 'hidden' && !el.matches('button'));
  const rowOf = (el) => el.name.split('.').slice(0, 2).join('.');
  const init = (form) => {
    if (form.dirty) return;
    const initial = new Map(visible(form).map((el) => [el, valueOf(el)]));
    const start = snapshot(form);
    const saves = () => [...form.querySelectorAll('[data-dirty-save]'), ...(form.id ? document.querySelectorAll(`[data-dirty-save][form="${form.id}"]`) : [])];
    const count = form.id ? document.querySelector(`[data-dirty-count="${form.id}"]`) : null;
    const refresh = () => {
      const dirty = visible(form).filter((el) => !initial.has(el) || valueOf(el) !== initial.get(el));
      visible(form).forEach((el) => el.classList.toggle('is-dirty', dirty.includes(el)));
      const changed = snapshot(form) !== start;
      saves().forEach((button) => (button.disabled = !changed));
      const rows = new Set(dirty.map(rowOf));
      if (count) count.textContent = changed && rows.size ? count.dataset.template.replace('{n}', rows.size) : '';
      document.querySelectorAll('[data-field-tab-btn]').forEach((tab) => {
        const dot = tab.querySelector('.tab-dot');
        if (dot) dot.hidden = !dirty.some((el) => el.closest('[data-col-group]')?.dataset.colGroup === tab.dataset.fieldTabBtn);
      });
      return { changed, rows };
    };
    form.dirty = { refresh, submitting: false };
    forms.add(form);
    refresh();
    form.addEventListener('submit', () => {
      const { rows } = refresh();
      if (form.hasAttribute('data-dirty-rows')) {
        [...form.elements].forEach((el) => {
          if (el.name?.startsWith('f.') && !rows.has(rowOf(el))) el.disabled = true;
        });
      }
      form.dirty.submitting = true;
    });
    // 칸 추가 · 삭제 · 끌어 옮기기(검색 설정 등)는 입력 이벤트가 없어 DOM 변화로 다시 본다
    let queued = false;
    new MutationObserver(() => {
      if (queued) return;
      queued = true;
      // requestAnimationFrame 은 숨은 창에서 돌지 않는다 - 바로 다음 차례에
      queueMicrotask(() => {
        queued = false;
        refresh();
      });
    }).observe(form, { childList: true, subtree: true, attributes: true, attributeFilter: ['checked', 'value'] });
  };
  document.querySelectorAll('form[data-dirty-form]').forEach(init);
  document.addEventListener('htmx:afterSwap', (event) => event.detail.target.querySelectorAll?.('form[data-dirty-form]').forEach(init));
  ['input', 'change'].forEach((type) =>
    document.addEventListener(type, (event) => event.target.form?.dirty?.refresh()),
  );
  window.addEventListener('beforeunload', (event) => {
    for (const form of forms) {
      if (form.isConnected && !form.dirty.submitting && form.dirty.refresh().changed) {
        event.preventDefault();
        return;
      }
    }
  });
})();

// [data-modal] 레이어(_components/modal): 안의 [data-modal-panel] 에 htmx 조각이 들어오면 열고, 닫으면 비운다.
// 실패해 사유와 함께 다시 그려도 열린 채로 둔다. 바깥(배경)을 누르거나 [data-modal-close] 를 누르면 닫는다.
document.addEventListener('htmx:afterSwap', (event) => {
  const panel = event.detail.target;
  const dialog = panel.closest && panel.closest('dialog[data-modal]');
  if (!dialog || !panel.matches('[data-modal-panel]') || !panel.firstElementChild || dialog.open) return;
  dialog.showModal();
  panel.querySelector('input:not([type=hidden]):not([readonly]), select, textarea')?.focus();
});
document.addEventListener('click', (event) => {
  const dialog = event.target.closest('dialog[data-modal]');
  if (!dialog) return;
  if (event.target === dialog || event.target.closest('[data-modal-close]')) dialog.close();
});
document.querySelectorAll('dialog[data-modal]').forEach((dialog) =>
  dialog.addEventListener('close', () => {
    dialog.querySelector('[data-modal-panel]').innerHTML = '';
  }),
);

// 검색 방식을 바꾸면 인덱스 사용 문구도 바꾼다(_components/searchFieldRow: option 의 data-index-ok · data-index-text)
document.addEventListener('change', (event) => {
  const select = event.target.closest('[data-index-select]');
  if (!select) return;
  const option = select.selectedOptions[0];
  const badge = select.parentElement.querySelector('[data-index-badge]');
  if (!option || !badge) return;
  const ok = option.dataset.indexOk === 'true';
  badge.textContent = (ok ? '✓ ' : '⚠ ') + option.dataset.indexText;
  badge.title = option.dataset.indexText;
  badge.classList.toggle('index-ok', ok);
  badge.classList.toggle('index-warn', !ok);
});

// 전체 선택: [data-check-all="이름"] 이 같은 표의 input[name=이름] 체크박스를 모두 켜고 끈다.
// 하나씩 바꾸면 머리 칸이 전체 · 일부(indeterminate) · 없음을 따라간다
document.addEventListener('change', (event) => {
  const target = event.target;
  const scope = target.closest('table') || document;
  if (target.matches('[data-check-all]')) {
    scope
      .querySelectorAll('input[type=checkbox][name="' + target.dataset.checkAll + '"]')
      .forEach((box) => {
        box.checked = target.checked;
      });
    return;
  }
  if (target.matches('input[type=checkbox][name]')) {
    const all = scope.querySelector('[data-check-all="' + target.name + '"]');
    if (!all) return;
    const boxes = [...scope.querySelectorAll('input[type=checkbox][name="' + target.name + '"]')];
    const checked = boxes.filter((box) => box.checked).length;
    all.checked = checked > 0 && checked === boxes.length;
    all.indeterminate = checked > 0 && checked < boxes.length;
  }
});

// 펼침 목록(details[data-dropdown], _components/projectSwitcher): 바깥을 누르거나 Esc 면 닫는다(Esc 는 단추로 초점을 돌린다)
document.addEventListener('click', (event) => {
  document.querySelectorAll('details[data-dropdown][open]').forEach((dropdown) => {
    if (!dropdown.contains(event.target)) dropdown.open = false;
  });
});
document.addEventListener('keydown', (event) => {
  if (event.key !== 'Escape') return;
  const dropdown = event.target.closest?.('details[data-dropdown][open]');
  if (!dropdown) return;
  dropdown.open = false;
  dropdown.querySelector('summary').focus();
});

// 왼쪽 메뉴 접기 · 펼치기(_layout/layout [data-sidebar-toggle]): <html data-sidebar="collapsed"> 로 접고, 이 브라우저에 기억한다(dc2-sidebar).
// 그리기 전 상태는 layout 머리 스크립트가 맞춘다 - 여기서는 단추 글자 · aria-expanded 만 맞추고 눌렀을 때 바꾼다
(() => {
  const button = document.querySelector('[data-sidebar-toggle]');
  if (!button) return;
  const root = document.documentElement;
  const sync = () => {
    const collapsed = root.dataset.sidebar === 'collapsed';
    const label = collapsed ? button.dataset.labelExpand : button.dataset.labelCollapse;
    button.setAttribute('aria-expanded', String(!collapsed));
    button.setAttribute('aria-label', label);
    button.title = label;
  };
  button.addEventListener('click', () => {
    const collapsed = root.dataset.sidebar !== 'collapsed';
    if (collapsed) root.dataset.sidebar = 'collapsed';
    else delete root.dataset.sidebar;
    try { localStorage.setItem('dc2-sidebar', collapsed ? 'collapsed' : 'open'); } catch (e) {}
    sync();
  });
  sync();
})();

// 왼쪽 칸 폭 조절([data-sidebar-resize="저장 키"], 사용자 요청 12-01): 오른쪽 경계를 끌면 CSS 변수 --저장 키 를 바꾸고 이 브라우저에 기억.
// 사용 화면 왼쪽 메뉴(_layout/layout, dc2-sidebar-w) · 프로젝트 관리 목록 칸(admin/index, dc2-admin-nav-w, 12-08). 폭을 재는 칸은 손잡이의 부모.
// 두 번 누르면 기억을 지우고 처음 폭으로(왼쪽 메뉴는 이름에 맞춘 폭 - 새로 고침 때 layout 의 맞춤 스크립트), 키보드는 ← → 로 16px 씩
document.querySelectorAll('[data-sidebar-resize]').forEach((handle) => {
  const root = document.documentElement;
  const key = handle.dataset.sidebarResize;
  const cssVar = '--' + key;
  const aside = handle.parentElement;
  const MIN = 160;
  const MAX = 480;
  // 정한 값(폭 애니메이션 중에도 목표 폭), 없으면 그려진 폭
  const current = () =>
    parseFloat(root.style.getPropertyValue(cssVar)) || Math.round(aside.getBoundingClientRect().width);
  const sync = () => {
    handle.setAttribute('aria-valuemin', MIN);
    handle.setAttribute('aria-valuemax', MAX);
    handle.setAttribute('aria-valuenow', current());
  };
  const set = (width, save) => {
    const w = Math.min(Math.max(Math.round(width), MIN), MAX);
    root.style.setProperty(cssVar, w + 'px');
    if (save) {
      try { localStorage.setItem(key, String(w)); } catch (e) {}
    }
    sync();
  };
  handle.addEventListener('pointerdown', (event) => {
    event.preventDefault();
    try { handle.setPointerCapture(event.pointerId); } catch (e) {}
    const left = aside.getBoundingClientRect().left;
    root.dataset.sidebarResizing = '';
    const move = (e) => set(e.clientX - left, false);
    const up = () => {
      handle.removeEventListener('pointermove', move);
      delete root.dataset.sidebarResizing;
      set(current(), true);
    };
    handle.addEventListener('pointermove', move);
    handle.addEventListener('pointerup', up, { once: true });
    handle.addEventListener('pointercancel', up, { once: true });
  });
  handle.addEventListener('dblclick', () => {
    try { localStorage.removeItem(key); } catch (e) {}
    root.style.removeProperty(cssVar);
    const body = aside.querySelector('#dc2-sidebar-body');
    if (!body) return sync();
    body.style.width = 'max-content';
    const natural = Math.ceil(body.getBoundingClientRect().width);
    body.style.width = '';
    root.style.setProperty(cssVar, Math.min(Math.max(natural + 8, 224), 288) + 'px');
    sync();
  });
  handle.addEventListener('keydown', (event) => {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    set(current() + (event.key === 'ArrowRight' ? 16 : -16), true);
  });
  sync();
});

// 눈 아이콘(_components/displayToggle)을 htmx 로 바꾼 뒤, 같은 대상을 가리키는 다른 눈(프로젝트: 왼쪽 목록 · 제목)도 새 상태로 맞춘다.
// 새로 들어온 눈은 beforeSwap 에서 data-fresh 로 표시해 afterSwap 에서 찾는다
document.addEventListener('htmx:beforeSwap', (event) => {
  if (event.detail.elt?.matches?.('form[data-display-toggle]')) {
    event.detail.serverResponse = event.detail.serverResponse.replace('data-display-toggle', 'data-display-toggle data-fresh');
  }
});
document.addEventListener('htmx:afterSwap', () => {
  const fresh = document.querySelector('form[data-display-toggle][data-fresh]');
  if (!fresh) return;
  fresh.removeAttribute('data-fresh');
  document.querySelectorAll('form[data-display-toggle]').forEach((form) => {
    if (form === fresh || form.getAttribute('action') !== fresh.getAttribute('action')) return;
    const copy = fresh.cloneNode(true);
    form.replaceWith(copy);
    htmx.process(copy);
  });
});

// 표 머리 따라 붙기(main.css .table-scroll): 스크롤하면 위에 붙는 머리(.sticky-head, 사용 화면의 검색 · 건수) 아래 끝과 목록 상자 윗변의
// 차이만큼 thead 를 내린다. 내리는 끝은 표 아래 끝(thead 가 표 밖으로 나가지 않게). 창 크기 · 검색 칸 줄바꿈 · 표 높이가 바뀌어도 다시 맞춘다
(() => {
  const head = document.querySelector('.sticky-head');
  const box = document.querySelector('.table-scroll');
  if (!head || !box) return;
  const table = box.querySelector('table');
  const thead = table && table.querySelector('thead');
  if (!thead) return;
  let queued = false;
  const place = () => {
    queued = false;
    const travel = Math.max(0, table.offsetHeight - thead.offsetHeight);
    const offset = Math.min(Math.max(0, head.getBoundingClientRect().bottom - box.getBoundingClientRect().top), travel);
    thead.style.transform = offset > 0 ? 'translateY(' + offset + 'px)' : '';
  };
  const queue = () => {
    if (!queued) {
      queued = true;
      requestAnimationFrame(place);
    }
  };
  // 스크롤은 그 자리에서 바로(다음 프레임으로 미루면 thead 가 한 프레임 늦게 따라와 떨려 보인다)
  addEventListener('scroll', place, { passive: true });
  addEventListener('resize', queue);
  const observer = new ResizeObserver(queue);
  observer.observe(head);
  observer.observe(table);
  place();
})();

// JSON 칸([data-json], json · jsonb 컬럼 - _components/typedInput · cellValue): 열 때 보기 좋게 펼치고(입력칸 값 · 목록 칸 title),
// 보내기 전에 입력칸 형식을 검사한다(틀리면 브라우저 입력 검사 말풍선 - htmx 도 보내기 전에 같은 검사를 본다). 빈 값은 NULL 이라 검사하지 않는다
(() => {
  const pretty = (text) => {
    try {
      return JSON.stringify(JSON.parse(text), null, 2);
    } catch (e) {
      return null;
    }
  };
  const apply = (root) =>
    root.querySelectorAll('[data-json]').forEach((el) => {
      if (el.dataset.jsonDone) return;
      el.dataset.jsonDone = '1';
      if (el.tagName === 'TEXTAREA') {
        const formatted = el.value.trim() && pretty(el.value);
        if (formatted) el.value = formatted;
      } else {
        const formatted = pretty(el.getAttribute('title') || '');
        if (formatted) el.title = formatted;
      }
    });
  const check = (el) =>
    el.setCustomValidity(!el.value.trim() || pretty(el.value) !== null ? '' : el.dataset.jsonInvalid);
  apply(document);
  document.addEventListener('htmx:afterSwap', (event) => apply(event.detail.target));
  document.addEventListener('input', (event) => {
    if (event.target.matches?.('textarea[data-json]')) check(event.target);
  });
  document.addEventListener(
    'submit',
    (event) => {
      const bad = [...event.target.querySelectorAll('textarea[data-json]')].filter((el) => {
        check(el);
        return !el.checkValidity();
      });
      if (bad.length) {
        event.preventDefault();
        event.stopImmediatePropagation();
        bad[0].reportValidity();
      }
    },
    true,
  );
})();

// 접기 · 펼치기 높이 애니메이션(사용자 요청 12-02, 사용 화면 왼쪽 메뉴 · 프로젝트 관리 메인 메뉴). 펼칠 땐 먼저 보이게 한 뒤 부르고,
// 접을 땐 끝나면 done 에서 숨긴다. 도중에 다시 누르면 앞 애니메이션은 취소(done 안 부름). reduced-motion 과 상관없이(이 PC 는 늘 켜져 있다)
window.dc2Slide = (el, open, done) => {
  el.getAnimations().forEach((a) => a.cancel());
  clearTimeout(el.dc2SlideTimer);
  const frames = [
    { height: '0px', opacity: 0 },
    { height: `${el.scrollHeight}px`, opacity: 1 },
  ];
  el.style.overflow = 'hidden';
  // 접을 땐 끝 모양(0)을 붙들어 숨기기 전 한 번 펼쳐 보이지 않게. 끝 처리는 타이머로(onfinish 는 화면을 안 그리는 탭에서 미뤄진다)
  el.animate(open ? frames : frames.reverse(), { duration: 200, easing: 'ease', fill: open ? 'none' : 'forwards' });
  el.dc2SlideTimer = setTimeout(() => {
    el.style.overflow = '';
    if (done) done();
  }, 200);
};

// 공통 UI 동작. 컴포넌트(jte/_components)가 다는 data-* 표식에 반응한다 - 화면마다 스크립트를 따로 두지 않는다.

// [data-confirm] 단추: 확인을 받은 뒤에만 폼을 보낸다(_components/iconDelete 등)
document.addEventListener('click', (event) => {
  const button = event.target.closest('[data-confirm]');
  if (button && !confirm(button.dataset.confirm)) {
    event.preventDefault();
  }
});

// 처리 중 표시: 누른 단추에 aria-busy(회전 표시는 main.css 의 [aria-busy=true]) + 다시 누르기 막기.
// - 폼 제출(새 화면으로 가는 것): 입력 검사를 통과하고 확인([data-confirm])도 받은 submit 만. 단추를 disabled 로 하면 단추의
//   name · value 가 빠지므로 막지 않고 표시 + 같은 폼 두 번 제출만 막는다. 뒤로 가기로 돌아오면(bfcache) 풀어 준다.
// - htmx 요청(테스트 단추 등): 요청을 보낸 단추, 폼이면 누른 단추에 표시하고 끝나면 푼다. 입력칸(자동완성)이 보낸 요청은 표시하지 않는다.
(() => {
  const busy = (button, on) => {
    if (!button || !button.matches('button, input[type=submit]')) return;
    if (on) {
      button.setAttribute('aria-busy', 'true');
      button.setAttribute('aria-disabled', 'true');
    } else {
      button.removeAttribute('aria-busy');
      button.removeAttribute('aria-disabled');
    }
  };
  document.addEventListener('submit', (event) => {
    const form = event.target;
    if (event.defaultPrevented || form.hasAttribute('hx-post') || form.hasAttribute('hx-get')) return;
    if (form.dataset.submitting) {
      event.preventDefault();
      return;
    }
    form.dataset.submitting = 'true';
    busy(event.submitter, true);
  });
  window.addEventListener('pageshow', (event) => {
    if (!event.persisted) return;
    document.querySelectorAll('form[data-submitting]').forEach((form) => delete form.dataset.submitting);
    document.querySelectorAll('[aria-busy=true]').forEach((button) => busy(button, false));
  });
  const requester = (detail) => detail.requestConfig?.triggeringEvent?.submitter || detail.elt;
  document.addEventListener('htmx:beforeRequest', (event) => busy(requester(event.detail), true));
  document.addEventListener('htmx:afterRequest', (event) => busy(requester(event.detail), false));
})();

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

// 입력칸에 딸린 ⓘ(_components/help forId): 단추는 Tab 순서에서 빠져 있어 설명을 그 칸의 aria-describedby 로 잇는다(화면 낭독기가 칸에서 읽는다).
// 레이어로 들어온 조각(htmx)에도
(() => {
  const link = (root) =>
    root.querySelectorAll?.('.help-tip[data-describes]').forEach((tip) => {
      const control = document.getElementById(tip.dataset.describes);
      if (!control) return;
      const ids = (control.getAttribute('aria-describedby') || '').split(/\s+/).filter(Boolean);
      if (!ids.includes(tip.id)) control.setAttribute('aria-describedby', [...ids, tip.id].join(' '));
    });
  link(document);
  document.addEventListener('htmx:afterSwap', (event) => link(event.detail.target));
})();

// 접히는 카드 제목 줄의 ⓘ 를 눌러도 카드가 접히지 않게(설명은 초점으로 뜬다)
document.addEventListener('click', (event) => {
  if (event.target.closest('summary .help-btn')) event.preventDefault();
});

// 접히는 카드 · 화면 안내의 접힘 상태 기억([data-remember-open="키"], _components/card · guide rememberKey): 이 브라우저에만(localStorage).
// 저장소를 못 쓰면(사생활 모드 등) 처음 상태 그대로. 레이어로 들어온 조각(htmx)에도 적용한다
(() => {
  const storeKey = (details) => 'card-open:' + details.dataset.rememberOpen;
  const restore = (root) =>
    root.querySelectorAll?.('details[data-remember-open]').forEach((details) => {
      try {
        const saved = localStorage.getItem(storeKey(details));
        if (saved !== null) details.open = saved === 'true';
      } catch (e) {
        /* 저장소를 못 쓰면 처음 상태 */
      }
    });
  restore(document);
  document.addEventListener('htmx:afterSwap', (event) => restore(event.detail.target));
  // toggle 은 올라가지 않으므로 잡는 단계에서 듣는다
  document.addEventListener(
    'toggle',
    (event) => {
      const details = event.target;
      if (!details.matches?.('details[data-remember-open]')) return;
      try {
        localStorage.setItem(storeKey(details), String(details.open));
      } catch (e) {
        /* 기억만 못 할 뿐 */
      }
    },
    true,
  );
})();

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

// combobox(_components/combobox): 입력하면 후보 목록(li[role=option][data-value])을 입력칸 바로 아래에 보이고,
// 고르면 보이는 칸에 이름 · hidden 에 값을 넣는다. 목록에서 고르지 않은 글자로는 제출하지 못한다(보이는 칸의 입력 검사).
// data-local 이면 받아 온 목록 안에서 입력으로 거르고, 아니면 서버가 거른 목록(htmx)을 그대로 보인다.
(() => {
  const parts = (box) => ({
    input: box.querySelector('[data-combobox-input]'),
    value: box.querySelector('[data-combobox-value]'),
    list: box.querySelector('[data-combobox-list]'),
  });
  const options = (list) => [...list.querySelectorAll('li[role=option]:not([hidden])')];
  const setValid = (box) => {
    const { input, value } = parts(box);
    // 필수가 아닌 칸("+ 추가" 처럼 고르면 바로 무언가 하는 칸)은 남은 글자로 폼 제출을 막지 않는다
    // 찾기 조건 칸(data-must-pick)은 비워 둘 수 있지만 친 글자는 목록에서 골라야 한다
    const mustPick = input.required || input.hasAttribute('data-must-pick');
    input.setCustomValidity(!mustPick || value.value || !input.value ? '' : document.body.dataset.msgPick);
  };
  const open = (box) => {
    const { input, list } = parts(box);
    // 후보가 아직 오지 않았으면 빈 상자를 띄우지 않는다
    if (!list.querySelector('li:not([hidden])')) {
      close(box);
      return;
    }
    list.hidden = false;
    input.setAttribute('aria-expanded', 'true');
  };
  const close = (box) => {
    const { input, list } = parts(box);
    list.hidden = true;
    input.setAttribute('aria-expanded', 'false');
    input.removeAttribute('aria-activedescendant');
    list.querySelectorAll('[aria-selected=true]').forEach((li) => li.setAttribute('aria-selected', 'false'));
  };
  const filter = (box) => {
    const { input, list } = parts(box);
    if (box.dataset.local === undefined) return;
    const keyword = input.value.trim().toLowerCase();
    let shown = 0;
    list.querySelectorAll('li[role=option]').forEach((li) => {
      // 이름(data-label)으로만 거른다 - 작은 설명(인덱스 이름 등)에 걸려 엉뚱한 후보가 남지 않게
      li.hidden = keyword !== '' && !(li.dataset.label || li.textContent).toLowerCase().includes(keyword);
      if (!li.hidden) shown++;
    });
    let empty = list.querySelector('[data-combobox-empty]');
    if (!empty) {
      empty = document.createElement('li');
      empty.dataset.comboboxEmpty = '';
      empty.className = 'combobox-empty';
      empty.textContent = box.dataset.emptyText || document.body.dataset.msgNoCandidates;
      list.append(empty);
    }
    empty.hidden = shown > 0 || list.querySelector('li[role=option]') === null;
  };
  const choose = (box, li) => {
    const { input, value } = parts(box);
    input.value = li.dataset.label || li.textContent.trim();
    value.value = li.dataset.value;
    setValid(box);
    close(box);
    // 다음 칸(예: 테이블 목록)이 이 값을 보고 다시 불러오게 알린다
    value.dispatchEvent(new Event('change', { bubbles: true }));
  };
  const move = (box, step) => {
    const { input, list } = parts(box);
    const items = options(list);
    if (items.length === 0) return;
    open(box);
    const current = items.findIndex((li) => li.getAttribute('aria-selected') === 'true');
    const next = items[(current + step + items.length) % items.length];
    items.forEach((li) => li.setAttribute('aria-selected', String(li === next)));
    if (!next.id) next.id = list.id + '-' + Math.random().toString(36).slice(2, 8);
    input.setAttribute('aria-activedescendant', next.id);
    next.scrollIntoView({ block: 'nearest' });
  };

  document.addEventListener('input', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (!box || !event.target.matches('[data-combobox-input]')) return;
    parts(box).value.value = '';
    setValid(box);
    filter(box);
    open(box);
  });
  document.addEventListener('focusin', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (box && event.target.matches('[data-combobox-input]') && parts(box).list.childElementCount > 0) {
      filter(box);
      open(box);
    }
  });
  document.addEventListener('focusout', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (!box || !event.target.matches('[data-combobox-input]')) return;
    // 글자를 정확히 다 쳤으면 고른 것으로 본다
    const { input, value, list } = parts(box);
    if (!value.value && input.value) {
      const exact = [...list.querySelectorAll('li[role=option]')].find(
        (li) => (li.dataset.label || li.textContent.trim()) === input.value.trim(),
      );
      if (exact) choose(box, exact);
    }
    close(box);
  });
  document.addEventListener('keydown', (event) => {
    const box = event.target.closest('[data-combobox]');
    if (!box || !event.target.matches('[data-combobox-input]')) return;
    const { list } = parts(box);
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      move(box, event.key === 'ArrowDown' ? 1 : -1);
    } else if (event.key === 'Enter' && !list.hidden) {
      const active = list.querySelector('li[aria-selected=true]');
      if (active) {
        event.preventDefault();
        choose(box, active);
      }
    } else if (event.key === 'Escape' && !list.hidden) {
      event.preventDefault();
      close(box);
    }
  });
  // 마우스로 고를 때 입력칸이 먼저 초점을 잃어 목록이 닫히지 않게 mousedown 에서 고른다
  document.addEventListener('mousedown', (event) => {
    const li = event.target.closest('[data-combobox-list] li[role=option]');
    if (!li || li.getAttribute('aria-disabled') === 'true') return;
    event.preventDefault();
    choose(li.closest('[data-combobox]'), li);
  });
  document.addEventListener('htmx:afterSwap', (event) => {
    const list = event.detail.target;
    if (!list.matches || !list.matches('[data-combobox-list]')) return;
    const box = list.closest('[data-combobox]');
    const { input, value } = parts(box);
    if (box.dataset.local !== undefined) {
      // 앞 칸이 바뀌어 목록을 새로 받았다 - 고른 값을 비운다
      input.value = '';
      value.value = '';
      setValid(box);
    }
    filter(box);
    if (document.activeElement === input) open(box);
  });
})();

// 추가형 목록([data-picklist]): 항목([data-pick-key])은 고르지 않은 것도 숨긴 채(입력 disabled) 그려 두고,
// 안의 combobox 에서 고르면 그 항목을 보이며 맨 끝으로, × ([data-pick-remove]) 를 누르면 숨기고 후보로 되돌린다.
// 폼으로 가는 순서는 화면 순서다(⠿ 로 바꾼 순서 포함).
(() => {
  const escapeKey = (key) => (window.CSS && CSS.escape ? CSS.escape(key) : key.replace(/"/g, '\\"'));
  const setEnabled = (item, enabled) =>
    item.querySelectorAll('input, select').forEach((el) => {
      el.disabled = !enabled;
    });
  const refreshEmpty = (picklist) => {
    const items = picklist.querySelector('[data-picklist-items]');
    const empty = picklist.querySelector('[data-picklist-empty]');
    if (empty) empty.hidden = !!items.querySelector('[data-pick-key]:not([hidden])');
  };

  document.addEventListener('change', (event) => {
    const value = event.target;
    const picklist = value.closest && value.closest('[data-picklist]');
    if (!picklist || !value.matches('[data-combobox-value]') || !value.value) return;
    const box = value.closest('[data-combobox]');
    const items = picklist.querySelector('[data-picklist-items]');
    const item = items.querySelector('[data-pick-key="' + escapeKey(value.value) + '"]');
    box.querySelector('[data-combobox-list] li[data-value="' + escapeKey(value.value) + '"]')?.remove();
    box.querySelector('[data-combobox-input]').value = '';
    value.value = '';
    if (!item) return;
    item.hidden = false;
    setEnabled(item, true);
    items.append(item);
    refreshEmpty(picklist);
    (item.querySelector('select') || item.querySelector('[data-pick-remove]'))?.focus();
  });

  document.addEventListener('click', (event) => {
    const button = event.target.closest('[data-pick-remove]');
    const picklist = button && button.closest('[data-picklist]');
    if (!picklist) return;
    const item = button.closest('[data-pick-key]');
    item.hidden = true;
    setEnabled(item, false);
    // 후보 목록으로 되돌린다(_components/pickOption 과 같은 모양)
    const list = picklist.querySelector('[data-combobox-list]');
    const li = document.createElement('li');
    li.setAttribute('role', 'option');
    li.setAttribute('aria-selected', 'false');
    li.dataset.value = item.dataset.pickKey;
    li.dataset.label = item.dataset.pickLabel;
    li.textContent = item.dataset.pickLabel;
    if (item.dataset.pickSub) {
      const sub = document.createElement('span');
      sub.className = 'combobox-sub';
      sub.textContent = ' ' + item.dataset.pickSub;
      li.append(sub);
    }
    list.prepend(li);
    refreshEmpty(picklist);
    picklist.querySelector('[data-combobox-input]')?.focus();
  });
})();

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

// 라이트 · 다크 테마([data-theme-toggle]). 고른 값은 이 브라우저에만 남긴다(저장이 막혀도 화면은 동작)
function syncThemeButtons() {
  const dark = document.documentElement.dataset.theme === 'dark';
  document.querySelectorAll('[data-theme-toggle]').forEach((button) => {
    button.setAttribute('aria-pressed', String(dark));
  });
}
document.addEventListener('click', (event) => {
  if (!event.target.closest('[data-theme-toggle]')) return;
  const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
  document.documentElement.dataset.theme = next;
  try {
    localStorage.setItem('dc2-theme', next);
  } catch (e) {
    // 저장소를 못 쓰면 이번 화면에서만 바뀐다
  }
  syncThemeButtons();
});
syncThemeButtons();

// 도움말(_components/help): 설명이 뜰 때 오른쪽(화면 · 가로 스크롤 상자)으로 넘치면 왼쪽으로 펼친다(.help-end 와 같은 모양).
// 자리가 화면 폭 · 배치에 따라 달라져(오른쪽 끝 버튼, 줄의 마지막 입력칸) 화면마다 alignEnd 를 정할 수 없어서 뜰 때마다 잰다.
const placeHelp = (event) => {
  const help = event.target.closest?.('.help');
  if (!help || help.classList.contains('help-end')) return;
  const tip = help.querySelector('.help-tip');
  help.classList.remove('help-flip');
  const box = help.closest('.overflow-x-auto');
  const right = box ? box.getBoundingClientRect().right : document.documentElement.clientWidth;
  if (tip.getBoundingClientRect().right > right) help.classList.add('help-flip');
};
document.addEventListener('mouseover', placeHelp);
document.addEventListener('focusin', placeHelp);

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

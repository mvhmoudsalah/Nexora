/* @mention suggestions in any text box, plus helpers for showing mentions and the badge. */
(function () {
  const style = document.createElement('style');
  style.textContent = `
  .nx-suggest{position:fixed;z-index:9999;background:#1c1c1e;color:#f2f2f7;border:1px solid #3a3a3c;
    border-radius:12px;max-height:220px;overflow:auto;min-width:220px;padding:4px}
  .nx-suggest div{padding:8px 10px;border-radius:8px;cursor:pointer}
  .nx-suggest div.on{background:#3a3a3c}
  .nx-badge{display:inline-block;width:1em;height:1em;margin-inline-start:4px;border-radius:50%;
    background:#1877f2;color:#fff;font:bold .75em/1.34em sans-serif;text-align:center;vertical-align:middle}
  .nx-mention{color:#1877f2;font-weight:600}`;
  document.head.appendChild(style);

  window.nexoraBadge = function (user) {
    const s = document.createElement('span');
    if (user && user.isVerified) { s.className = 'nx-badge'; s.textContent = '✓'; s.title = 'Verified'; }
    return s;
  };

  /* Call on an element that shows post or comment text. Safe: never uses innerHTML. */
  window.nexoraLinkMentions = function (el) {
    const parts = el.textContent.split(/((?<![\p{L}\p{N}\p{M}_.@\/])@[\p{L}\p{N}_.]{2,29}[\p{L}\p{N}_])/u);
    el.textContent = '';
    parts.forEach((p, i) => {
      if (i % 2 === 0) return el.append(p);
      const s = document.createElement('span'); s.className = 'nx-mention'; s.textContent = p; el.append(s);
    });
  };

  let box = null, field = null, users = [], on = 0, ticket = 0, timer;
  const close = () => { ticket++; clearTimeout(timer); if (box) box.remove(); box = null; };
  const typed = () => field.value.slice(0, field.selectionStart).match(/(^|[\s(])@([\p{L}\p{N}_.]+)$/u);

  function pick(u) {
    const m = typed(); if (!m) return close();
    const end = field.selectionStart;
    field.setRangeText('@' + u.username + ' ', end - m[2].length - 1, end, 'end');
    close(); field.focus();
    field.dispatchEvent(new Event('input', { bubbles: true }));
  }

  function draw() {
    if (!box) { box = document.createElement('div'); box.className = 'nx-suggest'; document.body.appendChild(box); }
    box.textContent = '';
    users.forEach((u, i) => {
      const row = document.createElement('div');
      if (i === on) row.className = 'on';
      row.append('@' + u.username, window.nexoraBadge(u));
      row.onmousedown = e => { e.preventDefault(); pick(u); };
      box.appendChild(row);
    });
    const r = field.getBoundingClientRect();
    box.style.left = r.left + 'px';
    const below = r.bottom + 4;
    box.style.top = (below + box.offsetHeight > innerHeight ? Math.max(4, r.top - box.offsetHeight - 4) : below) + 'px';
  }

  document.addEventListener('input', e => {
    if (!e.target.matches('textarea, input[type=text], input:not([type])')) return;
    field = e.target; close();
    const m = typed(); if (!m) return;
    const mine = ticket;
    timer = setTimeout(async () => {
      const res = await api('searchUsers', { prefix: m[2] });
      if (mine !== ticket || !field.isConnected || !res.ok || !res.data.length) return;
      users = res.data.slice(0, 6); on = 0; draw();
    }, 200);
  });

  document.addEventListener('keydown', e => {
    if (!box || e.target !== field) return;
    if (e.key === 'ArrowDown') on = (on + 1) % users.length;
    else if (e.key === 'ArrowUp') on = (on - 1 + users.length) % users.length;
    else if (e.key === 'Enter' || e.key === 'Tab') pick(users[on]);
    else if (e.key === 'Escape') close();
    else return;
    e.preventDefault(); e.stopImmediatePropagation();
    if (box) draw();
  }, true);

  document.addEventListener('focusout', e => { if (e.target === field) close(); });
})();

/* ---------------- connect to app.js (this file must load AFTER app.js) ---------------- */
(function () {
  if (typeof userName !== 'function') return;
  const badge = window.nexoraBadge;

  // blue badge next to names: posts, comments, friend lists, search, suggestions
  const baseUserName = userName;
  userName = function (u) {
    const a = baseUserName(u);
    if (u && u.isVerified) a.append(badge(u));
    return a;
  };

  // profile page: badge + "Verify" button that only the owner sees
  const baseViewProfile = viewProfile;
  viewProfile = async function (id) {
    const page = await baseViewProfile(id);
    const r = await api('getProfile', { userId: id });
    if (!r.ok) return page;
    const u = r.data, title = page.querySelector('.who h2');
    if (title && u.isVerified) title.append(badge(u));
    const actions = page.querySelector('.actions');
    if (actions && state.me.isOwner) {
      actions.append(h('button', { class: 'btn', onclick: async () => {
        const done = await act(api('setVerified', { userId: id, verified: !u.isVerified }), u.isVerified ? 'Badge removed' : 'User verified');
        if (done) { userCache.delete(id); route(); }
      } }, u.isVerified ? 'Remove badge' : 'Verify'));
    }
    return page;
  };

  // clickable @mentions in posts
  async function openMention(name) {
    const r = await api('searchUsers', { prefix: name });
    const u = r.ok && r.data.find(x => x.username.toLowerCase() === name.toLowerCase());
    if (u) location.hash = '#/profile/' + u.id; else toast('User not found.', 'err');
  }
  const MENTION = /((?<![\p{L}\p{N}\p{M}_.@\/])@[\p{L}\p{N}_.]{2,29}[\p{L}\p{N}_])/u;
  const mentionLinks = text => text.split(MENTION).map((part, i) => i % 2
    ? h('a', { class: 'nx-mention', href: '#', onclick: e => { e.preventDefault(); e.stopPropagation(); openMention(part.slice(1)); } }, part)
    : part);
  const baseLinkify = linkify;
  linkify = text => baseLinkify(text).flatMap(p => typeof p === 'string' ? mentionLinks(p) : [p]);

  // clickable @mentions in comments
  new MutationObserver(() => {
    document.querySelectorAll('.bubble-c > div:nth-child(2):not([data-nx])').forEach(el => {
      el.dataset.nx = '1';
      el.replaceChildren(...mentionLinks(el.textContent));
    });
  }).observe(document.body, { childList: true, subtree: true });

  NOTIF_TEXT.mention = 'mentioned you';

  // redraw in case the page was drawn before this file loaded
  if (state.me && mainEl && mainEl.isConnected) route();
})();
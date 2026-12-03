(function () {
  const css = `
  .nx-composer{background:#1c1c1e;border:1px solid #2c2c2e;border-radius:20px;padding:16px;margin:14px 0;
    box-shadow:0 6px 24px rgba(0,0,0,.35)}
  .nx-top{display:flex;gap:12px}
  .nx-avatar{width:44px;height:44px;border-radius:50%;object-fit:cover;background:#2c2c2e;flex:none}
  .nx-text{flex:1;background:#2c2c2e;border:1px solid transparent;border-radius:16px;outline:0;resize:none;
    color:#f2f2f7;font:16px/1.5 system-ui,-apple-system,sans-serif;padding:11px 14px;min-height:48px;max-height:260px}
  .nx-text:focus{border-color:#7c6cf0}
  .nx-text::placeholder{color:#8e8e93}
  .nx-prev{display:flex;gap:8px;flex-wrap:wrap;margin:12px 0 0 56px}
  .nx-pv{position:relative;width:96px;height:96px;border-radius:14px;overflow:hidden;background:#2c2c2e}
  .nx-pv img,.nx-pv video{width:100%;height:100%;object-fit:cover}
  .nx-pv button{position:absolute;top:5px;right:5px;border:0;border-radius:50%;width:22px;height:22px;
    background:rgba(0,0,0,.7);color:#fff;cursor:pointer}
  .nx-bar{display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin:14px 0 0 56px;padding-top:12px;
    border-top:1px solid #2c2c2e}
  .nx-btn{background:#2c2c2e;color:#e5e5ea;border:0;border-radius:999px;padding:8px 14px;font-size:14px;cursor:pointer}
  .nx-btn:hover{background:#3a3a3c}
  .nx-count{margin-left:auto;font-size:13px;color:#8e8e93}
  .nx-count.warn{color:#ff9f0a}.nx-count.over{color:#ff453a}
  .nx-post{background:#7c6cf0;color:#fff;border:0;border-radius:999px;padding:10px 24px;font-weight:600;cursor:pointer}
  .nx-post:hover{background:#6c5ce0}.nx-post:disabled{opacity:.4;cursor:not-allowed}
  .nx-err{color:#ff453a;font-size:13px;margin:10px 0 0 56px}
  @media(max-width:520px){.nx-prev,.nx-bar,.nx-err{margin-left:0}}`;
  const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);

  window.mountComposer = function (target, user, onPosted) {
    const host = typeof target === 'string' ? document.querySelector(target) : target;
    if (!host) return;
    const MAX = 10000, files = [];
    const name = user.displayName || user.username || '';
    host.innerHTML = `
      <div class="nx-composer">
        <div class="nx-top">
          <img class="nx-avatar" src="${user.avatarUrl || ''}" alt="">
          <textarea class="nx-text" rows="2" placeholder="What's on your mind, ${name}?"></textarea>
        </div>
        <div class="nx-prev"></div>
        <div class="nx-bar">
          <button class="nx-btn nx-photo" type="button">📷 Photo / Video</button>
          <select class="nx-btn nx-vis">
            <option value="public">🌍 Public</option>
            <option value="friends">👥 Friends</option>
            <option value="private">🔒 Only me</option>
          </select>
          <span class="nx-count">0 / ${MAX}</span>
          <button class="nx-post" disabled>Post</button>
        </div>
        <div class="nx-err" hidden></div>
        <input type="file" class="nx-file" accept="image/*,video/*" multiple hidden>
      </div>`;
    const q = s => host.querySelector(s);
    const text = q('.nx-text'), post = q('.nx-post'), err = q('.nx-err');

    function refresh() {
      const n = text.value.length;
      q('.nx-count').textContent = n + ' / ' + MAX;
      q('.nx-count').className = 'nx-count' + (n > MAX ? ' over' : n > MAX * .9 ? ' warn' : '');
      post.disabled = !text.value.trim() || n > MAX;
      text.style.height = 'auto';
      text.style.height = Math.min(text.scrollHeight, 260) + 'px';
    }
    text.addEventListener('input', refresh);
    text.addEventListener('keydown', e => {
      if ((e.ctrlKey || e.metaKey) && e.key === 'Enter' && !post.disabled) post.click();
    });
    q('.nx-photo').onclick = () => q('.nx-file').click();
    q('.nx-file').onchange = e => {
      for (const f of e.target.files) if (files.length < 10) files.push(f);
      e.target.value = ''; draw();
    };
    function draw() {
      const box = q('.nx-prev'); box.innerHTML = '';
      files.forEach((f, i) => {
        const u = URL.createObjectURL(f), v = f.type.startsWith('video');
        const d = document.createElement('div'); d.className = 'nx-pv';
        d.innerHTML = (v ? `<video src="${u}" muted></video>` : `<img src="${u}">`) + '<button type="button">✕</button>';
        d.querySelector('button').onclick = () => { files.splice(i, 1); draw(); };
        box.appendChild(d);
      });
    }
    async function upload(file) {
      const kind = file.type.startsWith('video') ? 'video' : 'image';
      const fd = new FormData();
      fd.append('file', file);
      fd.append('upload_preset', CONFIG.CLOUDINARY.uploadPreset);
      const r = await fetch(`https://api.cloudinary.com/v1_1/${CONFIG.CLOUDINARY.cloudName}/${kind}/upload`,
                            { method: 'POST', body: fd });
      const j = await r.json();
      if (!r.ok) throw new Error((j.error && j.error.message) || 'Upload failed');
      return { url: j.secure_url, type: kind };
    }
    post.onclick = async () => {
      post.disabled = true; post.textContent = 'Posting…'; err.hidden = true;
      try {
        const media = await Promise.all(files.map(upload));
        const created = await api.createPost(text.value.trim(), q('.nx-vis').value);
        for (const m of media) await api.addPostMedia(created.id, m.url, m.type);
        text.value = ''; files.length = 0; draw();
        if (onPosted) onPosted(created);
      } catch (e) {
        err.textContent = e.message || 'Could not post. Try again.';
        err.hidden = false;
      } finally { post.textContent = 'Post'; refresh(); }
    };
    refresh();
  };
})();
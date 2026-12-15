/*
 * api.js - the ONLY file that talks to the backend.
 *
 * Real mode  : every ApiController method becomes   POST {BASE_URL}/{methodName}
 *              body  = JSON object with the method's parameter names, e.g. login -> {usernameOrEmail, password}
 *              reply = the ApiResponse record as JSON: {ok, data, error}
 *              session = cookie (fetch uses credentials: 'include'), one ApiController per session
 * Contract   : enums travel as lowercase strings ("public", "friends", "hate_speech"...), the same text the
 *              model's toDb()/fromDb() use. Dates are ISO strings. Field names = the Java field names
 *              (id, username, authorId, likeCount...). Sets/Lists become JSON arrays.
 * Demo mode  : CONFIG.USE_MOCK = true runs everything in the browser (data resets on reload).
 */
const SERVER_URL_KEY = 'nx_server_url';
const SID_KEY = 'nx_sid';
const MOCK_KEY = 'nx_mobile_mock';
const USE_MOCK_DEFAULT = false;

function isNativeApp() {
  return !!(
    (window.Capacitor && typeof window.Capacitor.isNativePlatform === 'function' && window.Capacitor.isNativePlatform())
    || location.protocol === 'capacitor:'
    || location.protocol === 'ionic:'
  );
}

function normalizeServerOrigin(raw) {
  let s = String(raw || '').trim();
  if (!s) return '';
  if (!/^https?:\/\//i.test(s)) {
    const isLocal = /^(localhost|127\.0\.0\.1|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/i.test(s);
    s = (isLocal ? 'http://' : 'https://') + s;
  }
  try {
    return new URL(s).origin;
  } catch (e) {
    return '';
  }
}

function getServerOrigin() {
  if (!isNativeApp()) return location.origin;
  const builtIn = normalizeServerOrigin(window.NEXORA_MOBILE_ORIGIN);
  if (builtIn) return builtIn;
  try {
    const saved = normalizeServerOrigin(localStorage.getItem(SERVER_URL_KEY));
    if (saved) return saved;
  } catch (e) { /* storage blocked */ }
  return '';
}

function setServerOrigin(raw) {
  const origin = normalizeServerOrigin(raw);
  try {
    if (origin) localStorage.setItem(SERVER_URL_KEY, origin);
    else localStorage.removeItem(SERVER_URL_KEY);
    localStorage.removeItem(SID_KEY);
  } catch (e) { /* storage blocked */ }
  return origin;
}

function getAppOrigin() {
  return getServerOrigin() || location.origin;
}

const CONFIG = {
  get USE_MOCK() {
    if (USE_MOCK_DEFAULT) return true;
    if (!isNativeApp()) return false;
    try { return localStorage.getItem(MOCK_KEY) === '1'; } catch (e) { return false; }
  },
  set USE_MOCK(v) {
    try {
      if (v) localStorage.setItem(MOCK_KEY, '1');
      else localStorage.removeItem(MOCK_KEY);
    } catch (e) { /* ignore */ }
  },
  get BASE_URL() {
    const origin = getServerOrigin();
    return origin ? origin + '/api' : '';
  },
  CLOUDINARY: { cloudName: 'vqhrbqn9', uploadPreset: 'nexora_unsigned' },
};

async function api(method, args = {}) {
  if (CONFIG.USE_MOCK) return mock.call(method, args);
  const baseUrl = CONFIG.BASE_URL;
  if (!baseUrl) {
    return { ok: false, data: null, error: 'Server URL is not set. Enter your Railway URL below.' };
  }
  const headers = { 'Content-Type': 'application/json' };
  let sid = null;
  try { sid = localStorage.getItem(SID_KEY); } catch (e) { /* ignore */ }
  if (sid) headers['X-Session-Id'] = sid;
  try {
    const res = await fetch(`${baseUrl}/${method}`, {
      method: 'POST',
      headers,
      credentials: 'include',
      body: JSON.stringify(args),
    });
    const newSid = res.headers.get('X-Session-Id');
    if (newSid !== null) {
      try {
        if (newSid) localStorage.setItem(SID_KEY, newSid);
        else localStorage.removeItem(SID_KEY);
      } catch (e) { /* ignore */ }
    }
    const payload = await res.json();
    if (payload && payload.ok && (method === 'logout' || method === 'deactivateAccount' || method === 'deleteAccount')) {
      try { localStorage.removeItem(SID_KEY); } catch (e) { /* ignore */ }
    }
    return payload;
  } catch (e) {
    return { ok: false, data: null, error: 'Cannot reach the server.' };
  }
}

/* ------------------------------------------------------------------ */
/* File upload.                                                        */
/* Real mode : POST {BASE_URL}/upload  (multipart/form-data, field "file", session cookie)       */
/*             reply {ok, data: {url, type}, error}   url = absolute http(s) URL, type = "image"|"video"  */
/*             then the page calls addPostMedia {postId, url, type}, or updateProfile with avatarUrl.       */
/* Demo mode : images are resized in the browser and kept as data URLs, videos as temporary blob URLs.   */
/* ------------------------------------------------------------------ */
const UPLOAD_LIMITS = { image: 10 * 1024 * 1024, video: 100 * 1024 * 1024 };
const mediaKind = f => (f.type || '').startsWith('image/') ? 'image' : (f.type || '').startsWith('video/') ? 'video' : null;
const mediaSrc = u => (!CONFIG.USE_MOCK && u && u.startsWith('/') && CONFIG.BASE_URL) ? new URL(CONFIG.BASE_URL).origin + u : u;

async function shrinkImage(file, max, square) {
  const img = await new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = () => rej(new Error('bad image')); i.src = URL.createObjectURL(file); });
  let sx = 0, sy = 0, sw = img.naturalWidth, sh = img.naturalHeight;
  if (square) { const m = Math.min(sw, sh); sx = (sw - m) / 2; sy = (sh - m) / 2; sw = sh = m; }
  const k = Math.min(1, max / Math.max(sw, sh)), w = Math.round(sw * k), hh = Math.round(sh * k);
  const cv = document.createElement('canvas'); cv.width = w; cv.height = hh;
  cv.getContext('2d').drawImage(img, sx, sy, sw, sh, 0, 0, w, hh); URL.revokeObjectURL(img.src);
  return new Promise(res => cv.toBlob(res, 'image/jpeg', .85));
}
const blobToDataUrl = b => new Promise(res => { const r = new FileReader(); r.onload = () => res(r.result); r.readAsDataURL(b); });

async function uploadFile(file, opts = {}) {
  const kind = mediaKind(file);
  if (!kind) return { ok: false, data: null, error: 'Only images and videos can be uploaded.' };
  if (file.size > UPLOAD_LIMITS[kind]) return { ok: false, data: null, error: `${file.name} is too large (${UPLOAD_LIMITS[kind] >> 20} MB maximum).` };
  try {
    let body = file;
    if (kind === 'image' && (opts.avatar || CONFIG.USE_MOCK)) body = await shrinkImage(file, opts.avatar ? 512 : 1280, !!opts.avatar);
    if (CONFIG.USE_MOCK) return { ok: true, data: { url: kind === 'image' ? await blobToDataUrl(body) : URL.createObjectURL(file), type: kind }, error: null };
    const fd = new FormData(); fd.append('file', body, kind === 'image' && body !== file ? 'photo.jpg' : file.name);
    const c = CONFIG.CLOUDINARY;
    fd.append('upload_preset', c.uploadPreset);
    const res = await fetch(`https://api.cloudinary.com/v1_1/${c.cloudName}/${kind}/upload`, { method: 'POST', body: fd });
    const j = await res.json();
    if (!res.ok || !j.secure_url) return { ok: false, data: null, error: (j.error && j.error.message) || 'Upload failed.' };
    return { ok: true, data: { url: j.secure_url, type: kind }, error: null };
  } catch (e) { return { ok: false, data: null, error: 'Upload failed. Check your connection and try again.' }; }
}
/* ------------------------------------------------------------------ */
/* In-browser demo backend (mirrors ApiController behaviour)           */
/* ------------------------------------------------------------------ */
const mock = (() => {
  const ago = m => new Date(Date.now() - m * 60000).toISOString();
  let seq = 1000;
  const nid = () => ++seq;
  const db = {
    users: [
      { id: 1, username: '7ooqa', email: 'me@example.com', displayName: 'Mahmoud Salah', bio: 'Computer & Systems Engineering @ Zagazig. Java, Linux, networks.', avatarUrl: null, isActive: true, createdAt: ago(90000) },
      { id: 2, username: 'nour', email: 'nour@example.com', displayName: 'Nour Hassan', bio: 'Embedded systems & coffee.', avatarUrl: null, isActive: true, createdAt: ago(80000) },
      { id: 3, username: 'omar_k', email: 'omar@example.com', displayName: 'Omar Khaled', bio: 'Backend dev. JavaFX enjoyer.', avatarUrl: null, isActive: true, createdAt: ago(70000) },
      { id: 4, username: 'salma', email: 'salma@example.com', displayName: 'Salma Adel', bio: 'UI/UX + frontend.', avatarUrl: null, isActive: true, createdAt: ago(60000) },
      { id: 5, username: 'youssef', email: 'youssef@example.com', displayName: 'Youssef Tarek', bio: '', avatarUrl: null, isActive: true, createdAt: ago(50000) },
      { id: 6, username: 'mariam', email: 'mariam@example.com', displayName: 'Mariam Samir', bio: 'Security curious.', avatarUrl: null, isActive: true, createdAt: ago(40000) },
      { id: 7, username: 'karim', email: 'karim@example.com', displayName: 'Karim Nabil', bio: 'Graph theory nerd.', avatarUrl: null, isActive: true, createdAt: ago(30000) },
    ],
    pw: {},
    media: [{ id: 1, postId: 4, mediaType: 'image', mediaUrl: 'data:image/svg+xml;utf8,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 420"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#18253a"/><stop offset="1" stop-color="#0f141a"/></linearGradient></defs><rect width="800" height="420" fill="url(#g)"/><g stroke="#5B93FF" stroke-opacity=".6" stroke-width="2"><path d="M140 300L300 130L470 250L650 110M300 130L400 340M470 250L400 340"/></g><g fill="#5B93FF"><circle cx="140" cy="300" r="12"/><circle cx="300" cy="130" r="12"/><circle cx="470" cy="250" r="12"/><circle cx="400" cy="340" r="12"/></g><circle cx="650" cy="110" r="14" fill="#F3B64B"/></svg>') }],
    friends: [[1, 2], [1, 3], [2, 4], [3, 7], [4, 6]],
    follows: [[1, 4], [5, 1], [6, 1]],
    requests: [{ id: 1, fromId: 5, toId: 1, status: 'pending' }, { id: 2, fromId: 1, toId: 6, status: 'pending' }],
    posts: [
      { id: 1, authorId: 2, content: 'Finally got the Arduino sensor reading stable. #embedded #arduino', visibility: 'public', createdAt: ago(35), updatedAt: ago(35) },
      { id: 2, authorId: 3, content: 'JavaFX tip: keep your DB calls off the UI thread. #java #javafx', visibility: 'public', createdAt: ago(120), updatedAt: ago(120) },
      { id: 3, authorId: 4, content: 'Dark mode first. Always. #design', visibility: 'friends', createdAt: ago(300), updatedAt: ago(300) },
      { id: 4, authorId: 7, content: 'BFS finds the shortest path in an unweighted graph - friends of friends of friends. #graphs #algorithms', visibility: 'public', createdAt: ago(600), updatedAt: ago(600) },
      { id: 5, authorId: 1, content: 'Working on Nexora - social network graph analysis. #java #graphs', visibility: 'public', createdAt: ago(900), updatedAt: ago(900) },
      { id: 6, authorId: 5, content: 'Anyone up for a study group this weekend? #java', visibility: 'public', createdAt: ago(1500), updatedAt: ago(1500) },
    ],
    comments: [{ id: 1, postId: 5, authorId: 2, content: 'Looks great, ship it!', createdAt: ago(800) }],
    likes: [[2, 5], [3, 5], [1, 2], [1, 4]],
    saved: [[1, 2]],
    notifs: [
      { id: 1, userId: 1, actorId: 2, type: 'like', postId: 5, commentId: null, isRead: false, createdAt: ago(60) },
      { id: 2, userId: 1, actorId: 5, type: 'friend_request', postId: null, commentId: null, isRead: false, createdAt: ago(200) },
      { id: 3, userId: 1, actorId: 6, type: 'follow', postId: null, commentId: null, isRead: true, createdAt: ago(2000) },
    ],
    convs: [{ id: 1, groupId: null, members: [1, 2], createdAt: ago(4000) }, { id: 2, groupId: 1, members: [1, 2, 3], createdAt: ago(3000) }],
    messages: [
      { id: 1, conversationId: 1, senderId: 2, content: 'Hey! Did you finish the UML diagram?', createdAt: ago(90) },
      { id: 2, conversationId: 1, senderId: 1, content: 'Yes, v3 is done. Sending the ERD next.', createdAt: ago(80) },
      { id: 3, conversationId: 2, senderId: 3, content: 'Study session at 8 pm?', createdAt: ago(300) },
    ],
    groups: [{ id: 1, createdBy: 2, name: 'Java Study Group', description: 'OOP, JavaFX and JDBC help.', createdAt: ago(3000) }],
    gmembers: [{ groupId: 1, userId: 2, role: 'owner' }, { groupId: 1, userId: 1, role: 'member' }, { groupId: 1, userId: 3, role: 'member' }],
    blocks: [], reports: [],
    shares: [],
    settings: {},
  };
  db.users.forEach(u => (db.pw[u.id] = 'password123'));
  let me = +sessionStorage.getItem('mockMe') || null;

  const ok = d => ({ ok: true, data: d === undefined ? null : d, error: null });
  const bad = e => ({ ok: false, data: null, error: e });
  const fail = m => { throw new Error(m); };
  const need = () => me || fail('Please log in first.');
  const user = i => db.users.find(u => u.id === i);
  const isFriend = (a, b) => db.friends.some(f => f[0] === Math.min(a, b) && f[1] === Math.max(a, b));
  const blocked = (a, b) => db.blocks.some(x => (x[0] === a && x[1] === b) || (x[0] === b && x[1] === a));
  const canSee = (p, v) => p.authorId === v || (!blocked(p.authorId, v) && (p.visibility === 'public' || (p.visibility === 'friends' && isFriend(p.authorId, v))));
  const tags = t => [...new Set([...t.matchAll(/(?<![\p{L}\p{N}_/&])#([\p{L}\p{N}_]{1,100})/gu)].map(m => m[1].toLowerCase()))];
  const deco = p => ({ ...p, hashtags: tags(p.content), likeCount: db.likes.filter(l => l[1] === p.id).length, shareCount: db.shares.filter(s => s.postId === p.id).length, sharedByMe: db.shares.some(s => s.userId === me && s.postId === p.id), commentCount: db.comments.filter(c => c.postId === p.id).length, likedByMe: db.likes.some(l => l[0] === me && l[1] === p.id), savedByMe: db.saved.some(l => l[0] === me && l[1] === p.id) });
  const viewable = id => { const p = db.posts.find(x => x.id === id); if (!p || !canSee(p, need())) fail('Post not found.'); return p; };
  const notify = (to, actor, type, postId = null) => { if (to !== actor) db.notifs.unshift({ id: nid(), userId: to, actorId: actor, type, postId, commentId: null, isRead: false, createdAt: ago(0) }); };
  const page = (a, p) => a.slice((p || 0) * 20, (p || 0) * 20 + 20);
  const friendsOf = i => db.friends.filter(f => f.includes(i)).map(f => (f[0] === i ? f[1] : f[0])).filter(x => user(x).isActive);
  const memberRole = (g, u) => (db.gmembers.find(m => m.groupId === g && m.userId === u) || {}).role;
  const strip = u => ({ ...u });
  const settingsOf = i => db.settings[i] || (db.settings[i] = { userId: i, isPrivate: false, postVisibility: 'public', whoCanMessage: 'everyone', notifyEnabled: true, language: 'en', theme: 'dark' });
  const lastMsg = c => db.messages.filter(m => m.conversationId === c.id).reduce((t, m) => Math.max(t, +new Date(m.createdAt)), +new Date(c.createdAt));

  const H = {
    register: a => {
      if (!/^[\p{L}\p{N}_.]{3,30}$/u.test(a.username || '')) fail("Username must be 3 to 30 characters: letters, digits, '_' or '.'.");
      if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(a.email || '')) fail('Email address is not valid.');
      if ((a.password || '').length < 8) fail('Password must have at least 8 characters.');
      if (db.users.some(u => u.username === a.username)) fail('Username is already taken.');
      if (db.users.some(u => u.email === a.email.toLowerCase())) fail('Email is already registered.');
      const u = { id: nid(), username: a.username, email: a.email.toLowerCase(), displayName: null, bio: null, avatarUrl: null, isActive: true, createdAt: ago(0) };
      db.users.push(u); db.pw[u.id] = a.password; return strip(u);
    },
    login: a => {
      const id = (a.usernameOrEmail || '').trim().toLowerCase();
      const u = db.users.find(x => x.username.toLowerCase() === id || x.email === id);
      if (!u || db.pw[u.id] !== a.password || !u.isActive) fail('Wrong username/email or password.');
      me = u.id; sessionStorage.setItem('mockMe', me); return strip(u);
    },
    logout: () => { me = null; sessionStorage.removeItem('mockMe'); },
    getProfile: a => { need(); const u = user(a.userId); if (!u || !u.isActive || blocked(me, u.id)) fail('User not found.'); return strip(u); },
    searchUsers: a => { need(); const p = (a.prefix || '').toLowerCase(); return p ? db.users.filter(u => u.isActive && u.username.toLowerCase().startsWith(p) && !blocked(me, u.id)).slice(0, 20).map(strip) : []; },
    updateProfile: a => {
      const u = user(need()); const n = a.user || {};
      if (n.username && !/^[\p{L}\p{N}_.]{3,30}$/u.test(n.username)) fail("Username must be 3 to 30 characters: letters, digits, '_' or '.'.");
      if (n.username && db.users.some(x => x.id !== u.id && x.username === n.username)) fail('Username is already taken.');
      if (n.avatarUrl && !/^(https?:\/\/|data:image\/|blob:)/.test(n.avatarUrl)) fail('Avatar must be an http or https link (500 characters at most).');
      if (n.displayName && n.displayName.length > 60) fail('Display name can have 60 characters at most.');
      Object.assign(u, { username: n.username || u.username, displayName: n.displayName || null, bio: n.bio || null, avatarUrl: n.avatarUrl || null }); return strip(u);
    },
    changePassword: a => { const i = need(); if (db.pw[i] !== a.oldPassword) fail('Current password is wrong.'); if ((a.newPassword || '').length < 8) fail('Password must have at least 8 characters.'); if (a.newPassword === a.oldPassword) fail('New password must be different from the current one.'); db.pw[i] = a.newPassword; },
    deactivateAccount: () => { user(need()).isActive = false; H.logout(); },
    deleteAccount: a => { const i = need(); if (db.pw[i] !== a.password) fail('Password is wrong.'); db.users = db.users.filter(u => u.id !== i); H.logout(); },
    getSettings: () => ({ ...settingsOf(need()) }),
    updateSettings: a => Object.assign(settingsOf(need()), a.settings, { userId: me }),

    addFriend: a => {
      need(); if (a.friendId === me) fail('A user cannot send a request to themselves.');
      if (!user(a.friendId) || blocked(me, a.friendId)) fail('You cannot send a request to this user.');
      if (isFriend(me, a.friendId)) fail('You are already friends.');
      const rev = db.requests.find(r => r.fromId === a.friendId && r.toId === me && r.status === 'pending');
      if (rev) { H.acceptFriendRequest({ requestId: rev.id }); return { ...rev }; }
      if (db.requests.some(r => r.fromId === me && r.toId === a.friendId && r.status === 'pending')) fail('Request already sent.');
      const r = { id: nid(), fromId: me, toId: a.friendId, status: 'pending' }; db.requests.push(r); notify(a.friendId, me, 'friend_request'); return { ...r };
    },
    acceptFriendRequest: a => {
      const r = db.requests.find(x => x.id === a.requestId); if (!r) fail('Request not found.');
      if (r.toId !== need()) fail('Only the receiver can answer this request.'); if (r.status !== 'pending') fail('Request was already answered.');
      r.status = 'accepted'; db.friends.push([Math.min(r.fromId, r.toId), Math.max(r.fromId, r.toId)]); notify(r.fromId, me, 'friend_accept');
      return { userA: Math.min(r.fromId, r.toId), userB: Math.max(r.fromId, r.toId), since: ago(0) };
    },
    rejectFriendRequest: a => { const r = db.requests.find(x => x.id === a.requestId); if (!r) fail('Request not found.'); if (r.toId !== need()) fail('Only the receiver can answer this request.'); r.status = 'rejected'; },
    cancelFriendRequest: a => { const n = db.requests.length; db.requests = db.requests.filter(r => !(r.id === a.requestId && r.fromId === need() && r.status === 'pending')); return db.requests.length < n; },
    getPendingRequests: a => page(db.requests.filter(r => r.toId === need() && r.status === 'pending').reverse(), a.page),
    getSentRequests: a => page(db.requests.filter(r => r.fromId === need() && r.status === 'pending').reverse(), a.page),
    removeFriend: a => { need(); const n = db.friends.length; db.friends = db.friends.filter(f => !(f[0] === Math.min(me, a.friendId) && f[1] === Math.max(me, a.friendId))); db.requests = db.requests.filter(r => !((r.fromId === me && r.toId === a.friendId) || (r.fromId === a.friendId && r.toId === me))); return db.friends.length < n; },
    getFriends: a => { need(); return friendsOf(a.userId); },
    getMutualFriends: a => { need(); const b = friendsOf(a.b); return friendsOf(a.a).filter(x => b.includes(x)).sort((x, y) => x - y); },
    getRecommendations: () => {
      need(); const mine = friendsOf(me), score = {};
      mine.forEach(f => friendsOf(f).forEach(c => { if (c !== me && !mine.includes(c) && !blocked(me, c)) score[c] = (score[c] || 0) + 1; }));
      return Object.entries(score).map(([userId, mutualCount]) => ({ userId: +userId, mutualCount })).sort((x, y) => y.mutualCount - x.mutualCount || x.userId - y.userId);
    },
    getShortestPath: a => {
      need(); if (a.fromId === a.toId) return [a.fromId];
      const parent = { [a.fromId]: a.fromId }, q = [a.fromId];
      while (q.length) { const c = q.shift(); for (const n of friendsOf(c)) { if (n in parent) continue; parent[n] = c; if (n === a.toId) { const p = [n]; let k = n; while (k !== a.fromId) { k = parent[k]; p.unshift(k); } return p; } q.push(n); } }
      return [];
    },

    followUser: a => {
      need(); if (a.targetId === me) fail('A user cannot follow themselves.'); if (blocked(me, a.targetId)) fail('You cannot follow this user.');
      if (settingsOf(a.targetId).isPrivate && !isFriend(me, a.targetId)) fail('This account is private. Send a friend request instead.');
      if (db.follows.some(f => f[0] === me && f[1] === a.targetId)) return false; db.follows.push([me, a.targetId]); notify(a.targetId, me, 'follow'); return true;
    },
    unfollowUser: a => { need(); const n = db.follows.length; db.follows = db.follows.filter(f => !(f[0] === me && f[1] === a.targetId)); return db.follows.length < n; },
    getFollowers: a => { need(); return db.follows.filter(f => f[1] === a.userId).map(f => f[0]); },
    getFollowing: a => { need(); return db.follows.filter(f => f[0] === a.userId).map(f => f[1]); },

    createPost: a => {
      need(); const c = (a.content || '').trim(); if (!c) fail('Post content cannot be empty.'); if (c.length > 10000) fail('Post is too long (10000 characters maximum).');
      const p = { id: nid(), authorId: me, content: c, visibility: a.visibility || settingsOf(me).postVisibility, createdAt: ago(0), updatedAt: ago(0) }; db.posts.unshift(p); return deco(p);
    },
    getPost: a => deco(viewable(a.postId)),
    addPostMedia: a => {
      const p = viewable(a.postId); if (p.authorId !== me) fail('Only the author can add media to this post.');
      if (db.media.filter(m => m.postId === p.id).length >= 10) fail('A post can have 10 media files at most.');
      if (!a.url) fail('Media URL is required.');
      const m = { id: nid(), postId: p.id, mediaUrl: a.url, mediaType: a.type === 'video' ? 'video' : 'image' }; db.media.push(m); return m;
    },
    getPostMedia: a => { viewable(a.postId); return db.media.filter(m => m.postId === a.postId); },
    deleteMedia: a => { const m = db.media.find(x => x.id === a.mediaId); if (!m) return false; const p = db.posts.find(x => x.id === m.postId); if (!p || p.authorId !== me) fail('Only the author can do this.'); db.media = db.media.filter(x => x !== m); return true; },
    editPost: a => { const p = viewable(a.postId); if (p.authorId !== me) fail('Only the author can do this.'); if (!(a.content || '').trim()) fail('Post content cannot be empty.'); p.content = a.content.trim(); p.updatedAt = ago(0); return deco(p); },
    changePostVisibility: a => { const p = viewable(a.postId); if (p.authorId !== me) fail('Only the author can do this.'); p.visibility = a.visibility; return deco(p); },
    deletePost: a => { const p = viewable(a.postId); if (p.authorId !== me) fail('Only the author can do this.'); db.posts = db.posts.filter(x => x !== p); return true; },
    getUserPosts: a => {
      need();
      const own = db.posts.filter(p => p.authorId === a.authorId && canSee(p, me)).map(p => ({ ...deco(p), sortAt: p.createdAt }));
      // posts this user shared (only public originals, visible to the viewer) show up on their profile too
      const shared = db.shares.filter(s => s.userId === a.authorId).map(s => ({ s, p: db.posts.find(x => x.id === s.postId) }))
        .filter(({ p }) => p && canSee(p, me)).map(({ s, p }) => ({ ...deco(p), shareId: s.id, sharedBy: s.userId, shareContent: s.content || '', sharedAt: s.createdAt, sortAt: s.createdAt }));
      return page([...own, ...shared].sort((x, y) => new Date(y.sortAt) - new Date(x.sortAt)), a.page);
    },
    searchByHashtag: a => { need(); const t = (a.tag || '').replace(/^#/, '').toLowerCase(); if (!/^[\p{L}\p{N}_]{1,100}$/u.test(t)) fail('Hashtag must be 1 to 100 letters, digits or underscores (no spaces or symbols).'); return page(db.posts.filter(p => canSee(p, me) && tags(p.content).includes(t)).sort((x, y) => new Date(y.createdAt) - new Date(x.createdAt)), a.page).map(deco); },
    getTrendingHashtags: () => { need(); const c = {}; db.posts.filter(p => p.visibility === 'public').forEach(p => tags(p.content).forEach(t => (c[t] = (c[t] || 0) + 1))); return Object.entries(c).sort((x, y) => y[1] - x[1] || x[0].localeCompare(y[0])).slice(0, 10).map(([tag, count]) => ({ id: 0, tag, count })); },

    addComment: a => { viewable(a.postId); const c = (a.content || '').trim(); if (!c) fail('Comment cannot be empty.'); const cm = { id: nid(), postId: a.postId, authorId: me, content: c, createdAt: ago(0) }; db.comments.push(cm); notify(db.posts.find(p => p.id === a.postId).authorId, me, 'comment', a.postId); return cm; },
    editComment: a => { const c = db.comments.find(x => x.id === a.commentId); if (!c) fail('Comment not found.'); if (c.authorId !== need()) fail('Only the author can edit this comment.'); c.content = a.content; return c; },
    deleteComment: a => { const c = db.comments.find(x => x.id === a.commentId); if (!c) return false; const owner = db.posts.find(p => p.id === c.postId); if (c.authorId !== need() && owner.authorId !== me) fail('Only the comment author or the post owner can delete this.'); db.comments = db.comments.filter(x => x !== c); return true; },
    getComments: a => { viewable(a.postId); return page(db.comments.filter(c => c.postId === a.postId && !blocked(me, c.authorId)), a.page); },

    likePost: a => { const p = viewable(a.postId); if (db.likes.some(l => l[0] === me && l[1] === a.postId)) return false; db.likes.push([me, a.postId]); notify(p.authorId, me, 'like', p.id); return true; },
    unlikePost: a => { need(); const n = db.likes.length; db.likes = db.likes.filter(l => !(l[0] === me && l[1] === a.postId)); return db.likes.length < n; },
    savePost: a => { viewable(a.postId); if (db.saved.some(l => l[0] === me && l[1] === a.postId)) return false; db.saved.push([me, a.postId]); return true; },
    unsavePost: a => { need(); const n = db.saved.length; db.saved = db.saved.filter(l => !(l[0] === me && l[1] === a.postId)); return db.saved.length < n; },
    getSavedPosts: a => page(db.saved.filter(s => s[0] === need()).reverse().map(s => db.posts.find(p => p.id === s[1])).filter(p => p && canSee(p, me)), a.page).map(deco),
    sharePost: a => {
      const p = viewable(a.postId); if (p.visibility !== 'public' && p.authorId !== me) fail('Only public posts can be shared.');
      const s = { id: nid(), userId: me, postId: p.id, content: (a.content || '').trim().slice(0, 10000), createdAt: ago(0) }; db.shares.unshift(s); notify(p.authorId, me, 'share', p.id); return { ...s };
    },
    deleteShare: a => { need(); const n = db.shares.length; db.shares = db.shares.filter(s => !(s.id === a.shareId && s.userId === me)); return db.shares.length < n; },

    getNotifications: a => page(db.notifs.filter(n => n.userId === need() && (!a.unreadOnly || !n.isRead)), a.page),
    countUnreadNotifications: () => db.notifs.filter(n => n.userId === need() && !n.isRead).length,
    markNotificationRead: a => { const n = db.notifs.find(x => x.id === a.notificationId && x.userId === need()); if (n) n.isRead = true; return !!n; },
    markAllNotificationsRead: () => { let c = 0; db.notifs.forEach(n => { if (n.userId === need() && !n.isRead) { n.isRead = true; c++; } }); return c; },

    openChat: a => {
      need(); if (a.otherUserId === me) fail('You cannot message yourself.'); if (blocked(me, a.otherUserId)) fail('You cannot message this user.');
      const rule = settingsOf(a.otherUserId).whoCanMessage; if (rule === 'nobody' || (rule === 'friends' && !isFriend(me, a.otherUserId))) fail('This user does not accept messages from you.');
      let c = db.convs.find(x => !x.groupId && x.members.includes(me) && x.members.includes(a.otherUserId));
      if (!c) { c = { id: nid(), groupId: null, members: [me, a.otherUserId], createdAt: ago(0) }; db.convs.push(c); } return { ...c };
    },
    getConversations: a => page(db.convs.filter(c => c.members.includes(need())).sort((x, y) => lastMsg(y) - lastMsg(x)), a.page).map(c => ({ ...c })),
    sendMessage: a => {
      const c = db.convs.find(x => x.id === a.conversationId); if (!c) fail('Conversation not found.'); if (!c.members.includes(need())) fail('Only members can send messages.');
      const t = (a.content || '').trim(); if (!t) fail('Message cannot be empty.'); if (t.length > 5000) fail('Message is too long (5000 characters maximum).');
      const m = { id: nid(), conversationId: c.id, senderId: me, content: t, createdAt: ago(0) }; db.messages.push(m); c.members.filter(x => x !== me).forEach(x => notify(x, me, 'message')); return m;
    },
    getMessages: a => { const c = db.convs.find(x => x.id === a.conversationId); if (!c || !c.members.includes(need())) return []; return page(db.messages.filter(m => m.conversationId === c.id).sort((x, y) => new Date(y.createdAt) - new Date(x.createdAt) || y.id - x.id), a.page); },
    markConversationRead: a => { need(); db.notifs.forEach(n => { if (n.userId === me && n.type === 'message') n.isRead = true; }); },
    getUnreadMessageCount: () => db.notifs.filter(n => n.userId === need() && n.type === 'message' && !n.isRead).length,

    createGroup: a => {
      need(); const n = (a.name || '').trim(); if (!n || n.length > 100) fail('Group name must be 1 to 100 characters.');
      const g = { id: nid(), createdBy: me, name: n, description: (a.description || '').trim() || null, createdAt: ago(0) }; db.groups.push(g); db.gmembers.push({ groupId: g.id, userId: me, role: 'owner' });
      db.convs.push({ id: nid(), groupId: g.id, members: [me], createdAt: ago(0) }); return { ...g };
    },
    joinGroup: a => { need(); const g = db.groups.find(x => x.id === a.groupId); if (!g || blocked(g.createdBy, me)) fail('Group not found.'); if (memberRole(g.id, me)) return false; db.gmembers.push({ groupId: g.id, userId: me, role: 'member' }); db.convs.find(c => c.groupId === g.id).members.push(me); return true; },
    leaveGroup: a => { need(); const r = memberRole(a.groupId, me); if (!r) return false; if (r === 'owner') fail('The owner cannot leave. Transfer ownership or delete the group.'); db.gmembers = db.gmembers.filter(m => !(m.groupId === a.groupId && m.userId === me)); const c = db.convs.find(x => x.groupId === a.groupId); c.members = c.members.filter(x => x !== me); return true; },
    deleteGroup: a => { if (memberRole(a.groupId, need()) !== 'owner') fail('Only the owner can delete the group.'); db.groups = db.groups.filter(g => g.id !== a.groupId); db.gmembers = db.gmembers.filter(m => m.groupId !== a.groupId); db.convs = db.convs.filter(c => c.groupId !== a.groupId); return true; },
    removeGroupMember: a => {
      const by = memberRole(a.groupId, need()), t = memberRole(a.groupId, a.targetId);
      if (!by || by === 'member') fail('Only the owner or an admin can remove members.'); if (!t) return false; if (t === 'owner' || (t === 'admin' && by !== 'owner')) fail('You cannot remove this member.');
      db.gmembers = db.gmembers.filter(m => !(m.groupId === a.groupId && m.userId === a.targetId)); const c = db.convs.find(x => x.groupId === a.groupId); c.members = c.members.filter(x => x !== a.targetId); return true;
    },
    changeGroupRole: a => { if (memberRole(a.groupId, need()) !== 'owner') fail('Only the owner can change roles.'); const m = db.gmembers.find(x => x.groupId === a.groupId && x.userId === a.targetId); if (!m) fail('That user is not in this group.'); if (m.role === 'owner') fail("The owner's role cannot be changed."); m.role = a.role; },
    transferGroupOwnership: a => { if (memberRole(a.groupId, need()) !== 'owner') fail('Only the owner can transfer ownership.'); const t = db.gmembers.find(x => x.groupId === a.groupId && x.userId === a.newOwnerId); if (!t || a.newOwnerId === me) fail('Choose another member of this group.'); db.gmembers.find(x => x.groupId === a.groupId && x.userId === me).role = 'admin'; t.role = 'owner'; db.groups.find(g => g.id === a.groupId).createdBy = a.newOwnerId; },
    getGroup: a => { need(); const g = db.groups.find(x => x.id === a.groupId); if (!g || (!memberRole(g.id, me) && blocked(g.createdBy, me))) fail('Group not found.'); return { ...g }; },
    getMyGroups: () => db.groups.filter(g => memberRole(g.id, need())).sort((x, y) => x.name.localeCompare(y.name)).map(g => ({ ...g })),
    getGroupMembers: a => { if (!memberRole(a.groupId, need())) fail('Only members can see the member list.'); const o = { owner: 0, admin: 1, member: 2 }; return db.gmembers.filter(m => m.groupId === a.groupId).sort((x, y) => o[x.role] - o[y.role]).map(m => ({ ...m })); },
    openGroupChat: a => { if (!memberRole(a.groupId, need())) fail('Only members can open the group chat.'); return { ...db.convs.find(c => c.groupId === a.groupId) }; },

    blockUser: a => {
      need(); if (a.targetId === me) fail('A user cannot block themselves.'); if (db.blocks.some(b => b[0] === me && b[1] === a.targetId)) return false; db.blocks.push([me, a.targetId]);
      db.friends = db.friends.filter(f => !(f[0] === Math.min(me, a.targetId) && f[1] === Math.max(me, a.targetId)));
      db.follows = db.follows.filter(f => !((f[0] === me && f[1] === a.targetId) || (f[0] === a.targetId && f[1] === me)));
      db.requests = db.requests.filter(r => !((r.fromId === me && r.toId === a.targetId) || (r.fromId === a.targetId && r.toId === me))); return true;
    },
    unblockUser: a => { need(); const n = db.blocks.length; db.blocks = db.blocks.filter(b => !(b[0] === me && b[1] === a.targetId)); return db.blocks.length < n; },
    getBlockedUsers: () => db.blocks.filter(b => b[0] === need()).map(b => b[1]),
    reportPost: a => { const p = viewable(a.postId); if (p.authorId === me) fail('You cannot report your own post.'); if (db.reports.some(r => r.reporterId === me && r.postId === p.id)) fail('This item already exists.'); const r = { id: nid(), reporterId: me, postId: p.id, reportedUserId: null, reason: a.reason, details: a.details || null, status: 'open', createdAt: ago(0) }; db.reports.push(r); return r; },
    reportUser: a => { need(); if (a.userId === me) fail('You cannot report yourself'); if (db.reports.some(r => r.reporterId === me && r.reportedUserId === a.userId)) fail('This item already exists.'); const r = { id: nid(), reporterId: me, postId: null, reportedUserId: a.userId, reason: a.reason, details: a.details || null, status: 'open', createdAt: ago(0) }; db.reports.push(r); return r; },
    getReports: a => { if (need() !== 1) fail('Moderator access is required.'); return page(db.reports.filter(r => r.status === a.status), a.page); },
    resolveReport: a => { if (need() !== 1) fail('Moderator access is required.'); const r = db.reports.find(x => x.id === a.reportId); if (!r) fail('Report not found.'); if (a.status === 'open') fail('Choose reviewing, resolved or dismissed.'); r.status = a.status; r.reviewedBy = me; return r; },
  };

  return {
    async call(method, args) {
      await new Promise(r => setTimeout(r, 90));
      try {
        if (!H[method]) return bad('Not implemented in demo mode: ' + method);
        return ok(JSON.parse(JSON.stringify(H[method](args || {}) ?? null)));
      } catch (e) { return bad(e.message); }
    },
  };
})();
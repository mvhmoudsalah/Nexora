'use strict';
/* Nexora frontend - talks to the backend only through api() from api.js */

/* ---------------- helpers ---------------- */
const $ = (s, el = document) => el.querySelector(s);
const PAGE = 20;
const TOKEN_KEY = 'nx_token';
/* ---------------- language (English / العربية) ---------------- */
const LANG = (() => { try { return localStorage.getItem('nx_lang') === 'ar' ? 'ar' : 'en'; } catch (e) { return 'en'; } })();
const LOC = LANG === 'ar' ? 'ar-EG' : undefined;   // used for dates
const AR = {
  'A post can have 10 files at most.': 'يمكن إضافة 10 ملفات كحد أقصى في المنشور.', 'Accept': 'قبول', 'Accept request': 'قبول الطلب', 'Account': 'الحساب',
  'Account deactivated': 'تم تعطيل الحساب', 'Account deleted': 'تم حذف الحساب', 'Add': 'إضافة', 'Add a caption (optional)...': 'أضف تعليقًا (اختياري)...',
  'Add a photo': 'إضافة صورة', 'Add a photo (or drag one here)': 'إضافة صورة (أو اسحبها هنا)', 'Add friend': 'إضافة صديق',
  'Add friends to get suggestions.': 'أضف أصدقاء لتظهر لك اقتراحات.', 'Add photos or videos': 'إضافة صور أو فيديوهات', 'Alerts': 'التنبيهات',
  'Already have an account?': 'لديك حساب بالفعل؟', 'Anyone can see this post': 'يمكن لأي شخص رؤية هذا المنشور', 'Appearance': 'المظهر',
  'Are you sure?': 'هل أنت متأكد؟', 'Back': 'رجوع', 'Bio': 'نبذة', 'Block': 'حظر', 'Block user': 'حظر المستخدم', 'Blocked': 'المحظورون',
  'Blocking removes any friendship and follows, and you will no longer see each other.': 'الحظر يلغي الصداقة والمتابعة ولن يرى أحدكما الآخر.',
  'Cancel': 'إلغاء', 'Change visibility': 'تغيير من يمكنه الرؤية', 'Chat': 'محادثة', 'Chats': 'المحادثات', 'Choose an image file.': 'اختر ملف صورة.',
  'Close': 'إغلاق', 'Confirm': 'تأكيد', 'Confirm with your password': 'أكد بكلمة المرور', 'Copy link': 'نسخ الرابط', 'Create': 'إنشاء',
  'Create account': 'إنشاء حساب', 'Create your account': 'أنشئ حسابك', 'Current password': 'كلمة المرور الحالية', 'Dark': 'داكن', 'Deactivate': 'تعطيل',
  'Decline': 'رفض', 'Default post visibility': 'خصوصية المنشورات الافتراضية', 'Delete': 'حذف', 'Delete account': 'حذف الحساب', 'Delete forever': 'حذف نهائي',
  'Delete group': 'حذف المجموعة', 'Delete share': 'حذف المشاركة', 'Demote': 'إلغاء الإشراف', 'Description (optional)': 'الوصف (اختياري)',
  'Details (optional)': 'التفاصيل (اختياري)', 'Direct message': 'رسالة خاصة', 'Display name': 'الاسم المعروض', 'Edit': 'تعديل', 'Edit post': 'تعديل المنشور',
  'Edit profile': 'تعديل الملف الشخصي', 'Email': 'البريد الإلكتروني', 'Everyone': 'الجميع', 'Explore': 'استكشاف', 'Follow': 'متابعة', 'Followers': 'المتابعون',
  'Following': 'يتابع', 'Follows you': 'يتابعك', 'Friend added': 'تمت إضافة الصديق', 'Friend request sent': 'تم إرسال طلب الصداقة', 'Friends': 'الأصدقاء',
  'Group ID': 'معرّف المجموعة', 'Group chat': 'محادثة جماعية', 'Group created': 'تم إنشاء المجموعة', 'Group deleted': 'تم حذف المجموعة', 'Group name': 'اسم المجموعة',
  'Groups': 'المجموعات', 'Home': 'الرئيسية', 'JPG or PNG, cropped to a square.': 'JPG أو PNG، تُقص إلى مربع.', 'Join': 'انضمام', 'Join group': 'الانضمام للمجموعة',
  'Join the group to see its members.': 'انضم للمجموعة لترى أعضاءها.', 'Join to connect with friends and groups.': 'انضم لتتواصل مع الأصدقاء والمجموعات.',
  'Join with an ID': 'انضم بالمعرّف', 'Joined': 'انضممت', 'Joined group': 'تم الانضمام للمجموعة', 'Keep me logged in': 'ابقني مسجّل الدخول', 'Language': 'اللغة',
  'Leave': 'مغادرة', 'Leave this group?': 'مغادرة هذه المجموعة؟', 'Light': 'فاتح', 'Link copied': 'تم نسخ الرابط', 'Load more': 'عرض المزيد', 'Load older': 'عرض الأقدم',
  'Loading shared post...': 'جارٍ تحميل المنشور المشارك...', 'Log in': 'تسجيل الدخول', 'Log in to see what your network is up to.': 'سجّل الدخول لترى جديد أصدقائك.',
  'Log out': 'تسجيل الخروج', 'Make admin': 'جعله مشرفًا', 'Make owner': 'جعله المالك', 'Mark all read': 'تحديد الكل كمقروء', 'Message': 'رسالة', 'Messages': 'الرسائل',
  'Moderation': 'الإشراف', 'More': 'المزيد', 'New group': 'مجموعة جديدة', 'New here?': 'جديد هنا؟', 'New message': 'رسالة جديدة', 'New password (min 8)': 'كلمة مرور جديدة (8 على الأقل)',
  'New post': 'منشور جديد', 'Next': 'التالي', 'No conversations yet.': 'لا توجد محادثات بعد.', 'No description': 'لا يوجد وصف', 'No followers yet.': 'لا يوجد متابعون بعد.',
  'No friends yet.': 'لا يوجد أصدقاء بعد.', 'No posts here yet.': 'لا توجد منشورات هنا بعد.', 'No suggestions yet. They appear when your friends have friends.': 'لا توجد اقتراحات بعد. تظهر عندما يكون لأصدقائك أصدقاء.',
  'Nobody': 'لا أحد', 'Not following anyone yet.': 'لا تتابع أحدًا بعد.', 'Notifications': 'الإشعارات', 'Only friends can follow you': 'الأصدقاء فقط يمكنهم متابعتك',
  'Only me': 'أنا فقط', 'Only photos can be added to a comment.': 'يمكن إضافة الصور فقط إلى التعليق.', 'Only you can see this post': 'أنت فقط ترى هذا المنشور', 'Only your friends': 'أصدقاؤك فقط',
  'Open chat': 'فتح المحادثة', 'Ownership transferred': 'تم نقل الملكية', 'Password': 'كلمة المرور', 'Password (min 8 characters)': 'كلمة المرور (8 أحرف على الأقل)',
  'Password changed': 'تم تغيير كلمة المرور', 'People you may know': 'أشخاص قد تعرفهم', 'Photo / Video': 'صورة / فيديو', 'Post': 'نشر', 'Post deleted': 'تم حذف المنشور', 'Posted': 'تم النشر',
  'Posts': 'المنشورات', 'Previous': 'السابق', 'Privacy & preferences': 'الخصوصية والتفضيلات', 'Private account': 'حساب خاص', 'Profile': 'الملف الشخصي', 'Profile updated': 'تم تحديث الملف الشخصي',
  'Public': 'عام', 'Received': 'المستلمة', 'Remove': 'إزالة', 'Remove photo': 'إزالة الصورة', 'Remove this shared post from your profile?': 'إزالة هذا المنشور المشارك من ملفك الشخصي؟',
  'Report': 'إبلاغ', 'Report post': 'الإبلاغ عن المنشور', 'Report sent': 'تم إرسال البلاغ', 'Report user': 'الإبلاغ عن المستخدم', 'Request sent': 'تم إرسال الطلب', 'Requested': 'تم الطلب',
  'Requests': 'الطلبات', 'Role updated': 'تم تحديث الدور', 'Save': 'حفظ', 'Save settings': 'حفظ الإعدادات', 'Saved': 'المحفوظات', 'Saved on this device only': 'محفوظ على هذا الجهاز فقط',
  'Say hello!': 'قل مرحبًا!', 'Say something about this... (optional)': 'اكتب شيئًا عن هذا... (اختياري)', 'Search username...': 'ابحث عن اسم مستخدم...',
  'See how everyone is connected.': 'اكتشف كيف يرتبط الجميع.', 'Select a conversation.': 'اختر محادثة.', 'Send': 'إرسال', 'Sent': 'المرسلة', 'Settings': 'الإعدادات',
  'Settings saved': 'تم حفظ الإعدادات', 'Share now': 'شارك الآن', 'Share post': 'مشاركة المنشور', 'Share removed': 'تمت إزالة المشاركة', 'Share something with your network...': 'شارك شيئًا مع أصدقائك...',
  'Share to your profile': 'المشاركة على ملفك الشخصي', 'Something went wrong': 'حدث خطأ ما', 'Suggested for you': 'مقترح لك', 'Suggestions': 'اقتراحات', 'System': 'النظام',
  'That photo is too large (10 MB maximum).': 'الصورة كبيرة جدًا (10 ميجابايت كحد أقصى).', 'Theme': 'السمة', 'This deletes the group, its members and its chat.': 'سيحذف هذا المجموعة وأعضاءها ومحادثتها.',
  'This post and its comments will be deleted.': 'سيتم حذف هذا المنشور وتعليقاته.', 'This shared post is no longer available.': 'هذا المنشور المشارك لم يعد متاحًا.', 'Transfer': 'نقل',
  'Trending': 'الأكثر تداولًا', 'Unblock': 'إلغاء الحظر', 'Unblocked': 'تم إلغاء الحظر', 'Upload photo': 'رفع صورة', 'User blocked': 'تم حظر المستخدم', 'Username': 'اسم المستخدم',
  'Username or email': 'اسم المستخدم أو البريد', 'Video': 'فيديو', 'View photo': 'عرض الصورة', 'Visibility updated': 'تم تحديث الخصوصية', 'Welcome back': 'مرحبًا بعودتك',
  'Who can message me': 'من يمكنه مراسلتي', 'Who can see this post': 'من يمكنه رؤية هذا المنشور', 'Who can see this post?': 'من يمكنه رؤية هذا المنشور؟', 'Write a comment...': 'اكتب تعليقًا...',
  'Write a post': 'اكتب منشورًا', 'You': 'أنت', 'You are all caught up.': 'لقد شاهدت كل شيء.', 'You are already a member': 'أنت عضو بالفعل', 'You are not in any group yet.': 'لست في أي مجموعة بعد.',
  'You are now friends': 'أصبحتما صديقين', 'You have not blocked anyone.': 'لم تحظر أي شخص.', 'Your feed is empty. Add friends or follow people to see their posts.': 'صفحتك فارغة. أضف أصدقاء أو تابع أشخاصًا لترى منشوراتهم.',
  'Your profile and posts are hidden until you log in again and reactivate.': 'سيتم إخفاء ملفك ومنشوراتك حتى تسجّل الدخول وتعيد التفعيل.',
  "What's happening? Use #hashtags": 'ماذا يحدث؟ استخدم #الوسوم', 'View profile': 'عرض الملف الشخصي', 'Password & security': 'كلمة المرور', 'Change password': 'تغيير كلمة المرور',
  'Nothing trending yet.': 'لا يوجد شيء رائج بعد.', 'Sign up': 'إنشاء حساب', 'Create an account': 'أنشئ حسابًا',
  'Friends, groups and the shortest path between any two people, all in one place.': 'الأصدقاء والمجموعات وأقصر طريق بين أي شخصين، كل ذلك في مكان واحد.', 'now': 'الآن', 'Edit group': 'تعديل المجموعة', 'Members': 'الأعضاء', 'Search': 'بحث', 'Users': 'المستخدمون', 'Tags': 'الوسوم',
};
const AR_PAT = [
  [/^(\d+) mutual friends?$/, '$1 صديق مشترك'], [/^(\d+) mutual$/, '$1 مشترك'], [/^(\d+) posts?$/, '$1 منشور'],
  [/^(\d+)m$/, '$1د'], [/^(\d+)h$/, '$1س'], [/^(\d+)d$/, '$1ي'], [/^· (\d+)m$/, '· $1د'], [/^· (\d+)h$/, '· $1س'], [/^· (\d+)d$/, '· $1ي'], [/^· now$/, '· الآن'],
  [/^(\d+) Followers$/i, '$1 متابع'], [/^(\d+) Following$/i, '$1 يتابع'],
];
function trText(t) {
  const k = t.trim(); if (!k) return t;
  let v = AR[k];
  if (v === undefined) for (const [re, r] of AR_PAT) if (re.test(k)) { v = k.replace(re, r); break; }
  return v === undefined ? t : t.replace(k, v);
}
const TR_SKIP = 'script, style, textarea, input, .post-body, .bubble-c, .bio, .msg, .chat-body .txt';   // never translate what people wrote
function trTree(root) {
  if (root.nodeType === 3) { if (!(root.parentElement && root.parentElement.closest(TR_SKIP))) { const n = trText(root.nodeValue); if (n !== root.nodeValue) root.nodeValue = n; } return; }
  if (root.nodeType !== 1 || root.closest(TR_SKIP)) return;
  const w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
  const texts = []; for (let n = w.nextNode(); n; n = w.nextNode()) texts.push(n);
  texts.forEach(n => { if (!(n.parentElement && n.parentElement.closest(TR_SKIP))) { const v = trText(n.nodeValue); if (v !== n.nodeValue) n.nodeValue = v; } });
  [root, ...root.querySelectorAll('[placeholder],[title],[aria-label]')].forEach(el => {
    if (el.closest && el.closest('.post-body')) return;
    ['placeholder', 'title', 'aria-label'].forEach(a => { if (el.hasAttribute && el.hasAttribute(a)) { const v = trText(el.getAttribute(a)); if (v !== el.getAttribute(a)) el.setAttribute(a, v); } });
  });
}
function setLang(l) {
  l = l === 'ar' ? 'ar' : 'en';
  if (l === LANG) return;
  try { localStorage.setItem('nx_lang', l); if (localStorage.getItem('nx_lang') === l) location.reload(); } catch (e) { /* storage blocked */ }
}
if (LANG === 'ar') {
  document.documentElement.lang = 'ar'; document.documentElement.dir = 'rtl';
  new MutationObserver(ms => ms.forEach(m => {
    if (m.type === 'childList') m.addedNodes.forEach(trTree);
    else if (m.type === 'characterData') trTree(m.target);
    else if (m.type === 'attributes') trTree(m.target);
  })).observe(document.body, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ['placeholder', 'title', 'aria-label'] });
  trTree(document.body);
}


const lc = v => String(v == null ? '' : v).toLowerCase();

/* Any click handler that is async locks its button until it finishes, so a double click can never run it twice. */
function lockClick(el, fn) {
  return function (e) {
    if (el.dataset.busy) return;
    const r = fn.call(this, e);
    if (r && typeof r.then === 'function') {
      el.dataset.busy = '1'; el.classList.add('busy');
      const done = () => { delete el.dataset.busy; el.classList.remove('busy'); };
      Promise.resolve(r).then(done, done);
    }
    return r;
  };
}
function h(tag, props, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (v === false || v == null) continue;
    if (k === 'class') el.className = v;
    else if (k === 'html') el.innerHTML = v;
    else if (k === 'value') el.value = v;
    else if (k === 'checked') el.checked = !!v;
    else if (k === 'onclick') el.addEventListener('click', lockClick(el, v));
    else if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else el.setAttribute(k, v === true ? '' : v);
  }
  kids.flat(Infinity).forEach(c => { if (c != null && c !== false) el.append(c.nodeType ? c : document.createTextNode(c)); });
  return el;
}

const ICONS = {
  home: '<path d="M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="M21 21l-4.3-4.3"/>',
  bell: '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10 21a2 2 0 0 0 4 0"/>',
  chat: '<path d="M21 12a8 8 0 0 1-11.6 7.1L3 21l1.9-5.4A8 8 0 1 1 21 12z"/>',
  user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
  users: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0"/><circle cx="17.5" cy="9" r="2.5"/><path d="M17 14.2A5.5 5.5 0 0 1 21.5 20"/>',
  group: '<rect x="3" y="3" width="7" height="7" rx="2"/><rect x="14" y="3" width="7" height="7" rx="2"/><rect x="3" y="14" width="7" height="7" rx="2"/><rect x="14" y="14" width="7" height="7" rx="2"/>',
  bookmark: '<path d="M6 3h12v18l-6-4-6 4z"/>',
  gear: '<circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1"/>',
  shield: '<path d="M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z"/>',
  heart: '<path d="M12 21s-8-5.5-8-11a4.5 4.5 0 0 1 8-2.8A4.5 4.5 0 0 1 20 10c0 5.5-8 11-8 11z"/>',
  share: '<path d="M4 12v7a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-7"/><path d="M12 3v12M8 7l4-4 4 4"/>',
  more: '<circle cx="5" cy="12" r="1.4"/><circle cx="12" cy="12" r="1.4"/><circle cx="19" cy="12" r="1.4"/>',
  image: '<rect x="3" y="4" width="18" height="16" rx="3"/><circle cx="9" cy="10" r="1.8"/><path d="M21 16l-5-5-8 8"/>', camera: '<path d="M4 8h3l2-3h6l2 3h3v11H4z"/><circle cx="12" cy="13" r="3.5"/>',
  plus: '<path d="M12 5v14M5 12h14"/>', back: '<path d="M15 5l-7 7 7 7"/>',
  send: '<path d="M22 2L11 13"/><path d="M22 2l-7 20-4-9-9-4z"/>',
  check: '<path d="M5 12l5 5L20 7"/>', x: '<path d="M6 6l12 12M18 6L6 18"/>',
  lock: '<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/>',
  globe: '<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18"/>',
  logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="M16 17l5-5-5-5M21 12H9"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16z"/>', trash: '<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/>',
  flag: '<path d="M5 21V4M5 4h11l-2 4 2 4H5"/>', block: '<circle cx="12" cy="12" r="9"/><path d="M5.6 5.6l12.8 12.8"/>',
};
function icon(name, filled) { return h('span', { class: 'ic' + (filled ? ' filled' : ''), html: `<svg viewBox="0 0 24 24">${ICONS[name] || ''}</svg>` }); }

/* Backend sends ISO dates without a timezone ("2026-12-05T10:00:00"). Those are UTC: without the "Z" the browser
   reads them as LOCAL time, so in Egypt (UTC+2) every new post looked "2h" old. */
function parseDate(d) {
  if (d instanceof Date) return d;
  if (typeof d === 'string') {
    const hasZone = /(Z|UTC|GMT|[+-]\d{2}:?\d{2})$/i.test(d.trim());
    if (/^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}/.test(d)) { if (!hasZone) d = d.replace(' ', 'T') + 'Z'; }
    else if (!hasZone && /[A-Za-z]{3}/.test(d)) d = d + ' UTC';   // text like "Dec 11, 2026, 9:30:34 PM" (no zone): it is UTC too
  }
  return new Date(d);
}
function fullDate(d) {
  const x = parseDate(d); if (isNaN(x)) return '';
  const opt = { month: 'short', day: 'numeric' }; if (x.getFullYear() !== new Date().getFullYear()) opt.year = 'numeric';
  return x.toLocaleDateString(LOC, opt) + (LANG === 'ar' ? ' في ' : ' at ') + x.toLocaleTimeString(LOC, { hour: 'numeric', minute: '2-digit' });
}
function timeAgo(d) {
  const s = (Date.now() - parseDate(d).getTime()) / 1000;
  if (!isFinite(s)) return '';
  if (s < 60) return 'now'; if (s < 3600) return Math.floor(s / 60) + 'm'; if (s < 86400) return Math.floor(s / 3600) + 'h';
  if (s < 604800) return Math.floor(s / 86400) + 'd';
  return parseDate(d).toLocaleDateString(LOC, { month: 'short', day: 'numeric' });
}
/* A post with only photos/videos has no text. The backend rejects empty content, so we store an invisible character. */
const NO_TEXT = '\u200B';
const visibleText = t => (t || '').replace(/\u200B/g, '');
const SHARE_TAG = /\n?\[share:(\d+)\]/;           // a post that shares another post: its own likes/comments
const HIDDEN_SHARE = '[nx:hidden-share]';          // old-style share record kept only for counters/notifications
const postText = c => visibleText(c).replace(SHARE_TAG, '').trim();
const IMG_TAG = /\[img:((?:https?:)?\/[^\]\s]+)\]/;   // a photo inside a comment

function toast(msg, type) {
  const t = h('div', { class: 'toast ' + (type || '') }, msg);
  $('#toasts').append(t); setTimeout(() => t.remove(), 3200);
}
async function act(promise, okMsg) { // runs an api call, shows errors, returns data or undefined
  const r = await promise;
  if (!r.ok) { toast(r.error || 'Something went wrong', 'err'); return undefined; }
  if (okMsg) toast(okMsg, 'ok');
  return r.data === null ? true : r.data;
}

function openModal(title, body, actions) {
  const close = () => ov.remove();
  const ov = h('div', { class: 'overlay', onclick: e => { if (e.target === ov) close(); } },
    h('div', { class: 'modal' }, title && h('h3', null, title), body, actions && h('div', { class: 'actions' }, actions(close))));
  document.body.append(ov);
  const first = $('input,textarea', ov); if (first) first.focus();
  return close;
}
function confirmDialog(text, label = 'Confirm', danger = true) {
  return new Promise(res => {
    openModal('Are you sure?', h('p', { class: 'muted' }, text), close => [
      h('button', { class: 'btn', onclick: () => { close(); res(false); } }, 'Cancel'),
      h('button', { class: 'btn ' + (danger ? 'danger' : 'primary'), onclick: () => { close(); res(true); } }, label)]);
  });
}
const spinner = () => h('div', { class: 'spinner' });
const empty = (ic, text) => h('div', { class: 'empty' }, icon(ic), h('div', null, text));

/* ---------------- state & user cache ---------------- */
const state = { friendIds: new Set(), sentTo: new Set(), me: null, settings: null, liked: new Set(), saved: new Set(), timers: [], badges: { notif: 0, msg: 0 } };
const userCache = new Map();
function getUser(id) {
  if (!userCache.has(id)) userCache.set(id, api('getProfile', { userId: id }).then(r => r.ok ? r.data : { id, username: 'user' + id, displayName: null }));
  return userCache.get(id);
}
const clean = v => (v == null || /^(null|undefined)$/i.test(String(v).trim())) ? '' : v;   // backend sometimes sends the TEXT "null"
const nameOf = u => clean(u.displayName) || u.username;
const AV_COLORS = [['#5B93FF', '#3A5FD9'], ['#2FBF8F', '#1E8F7A'], ['#F0A64A', '#D9732B'], ['#EE6A8B', '#C23E6B'], ['#9B7BEA', '#6A4FC4'], ['#3DB8D9', '#2B7FB3'], ['#E8806A', '#C4503F'], ['#7C8CF0', '#4F5BC9']];
function avatar(u, size = 40) {
  const [c1, c2] = AV_COLORS[u.id % AV_COLORS.length];
  const base = { class: 'avatar', style: `width:${size}px;height:${size}px;font-size:${Math.round(size * .4)}px;background:linear-gradient(145deg,${c1},${c2})` };
  if (u.avatarUrl && /^(https?:|data:image\/|blob:|\/)/i.test(u.avatarUrl)) return h('span', base, h('img', { src: mediaSrc(u.avatarUrl), alt: '' }));
  return h('span', base, (nameOf(u)[0] || '?').toUpperCase());
}
/* Graph motif: a deterministic "constellation" of nodes and edges, seeded per user. */
function constellation(seed, W = 600, H = 200, n = 18, animate = false) {
  let a = (seed * 2654435761 + 1013904223) >>> 0;
  const rnd = () => { a = (a + 0x6D2B79F5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
  const pts = Array.from({ length: n }, () => [Math.round(rnd() * W), Math.round(rnd() * H), 2 + rnd() * 2.4]);
  const seen = new Set(), lines = [];
  pts.forEach((p, i) => {
    pts.map((q, j) => [j, (p[0] - q[0]) ** 2 + (p[1] - q[1]) ** 2]).filter(x => x[0] !== i).sort((x, y) => x[1] - y[1]).slice(0, 2).forEach(([j]) => {
      const k = i < j ? i + '-' + j : j + '-' + i; if (seen.has(k)) return; seen.add(k);
      lines.push(`<line pathLength="1" style="--d:${(lines.length * 0.045).toFixed(2)}s" x1="${p[0]}" y1="${p[1]}" x2="${pts[j][0]}" y2="${pts[j][1]}"/>`);
    });
  });
  const hot = new Set([Math.floor(rnd() * n), Math.floor(rnd() * n), Math.floor(rnd() * n)]);
  const dots = pts.map((p, i) => hot.has(i) ? `<circle class="halo" cx="${p[0]}" cy="${p[1]}" r="${p[2] * 3.2}"/><circle class="hot" cx="${p[0]}" cy="${p[1]}" r="${p[2] + .6}"/>` : `<circle class="n" style="--d:${(.15 + i * .05).toFixed(2)}s" cx="${p[0]}" cy="${p[1]}" r="${p[2]}"/>`);
  // Animated "shortest path": a route that draws itself through a few nodes, then a pulse keeps travelling along it.
  let route = '';
  if (animate === true) {
    const ids = [...new Set([...hot, 0, Math.floor(n / 2), n - 1])].slice(0, 5).sort((x, y) => pts[x][0] - pts[y][0]);
    const d = 'M' + ids.map(i => pts[i][0] + ' ' + pts[i][1]).join(' L');
    route = `<path class="route" pathLength="1" d="${d}"/><circle class="pulse" r="5"><animateMotion dur="5s" begin="2.6s" repeatCount="indefinite" path="${d}"/></circle>`;
  }
  return h('div', { class: 'cover-art', style: 'width:100%;height:100%', html: `<svg class="constellation${animate ? ' anim' : ''}" viewBox="0 0 ${W} ${H}" preserveAspectRatio="xMidYMid slice" aria-hidden="true">${lines.join('')}${route}${dots.join('')}</svg>` });
}
let _lg = 0;
/* Nexora mark: the letter N built from graph edges (one continuous path) and four nodes; the amber node is the "hot" end of the path. */
function logoSvg(anim) {
  const id = 'lg' + (++_lg);
  return `<svg class="logo${anim ? ' anim' : ''}" viewBox="0 0 32 32" aria-hidden="true"><defs><linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="4" y1="4" x2="28" y2="28"><stop offset="0" stop-color="var(--accent)"/><stop offset="1" stop-color="var(--accent2)"/></linearGradient></defs><path class="n-edges" pathLength="1" d="M7 26V6l18 20V6" fill="none" stroke="url(#${id})" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/><g fill="url(#${id})"><circle class="nd" style="--i:0" cx="7" cy="26" r="3"/><circle class="nd" style="--i:1" cx="7" cy="6" r="3"/><circle class="nd" style="--i:2" cx="25" cy="26" r="3"/></g><circle class="nd hot" style="--i:3" cx="25" cy="6" r="3.3" fill="var(--amber)"/>${anim ? '<circle class="pulse-dot" r="1.7" fill="#fff"><animateMotion dur="3.2s" begin="2.4s" repeatCount="indefinite" path="M7 26V6L25 26V6"/></circle>' : ''}</svg>`;
}
const brand = () => h('div', { class: 'brand', html: logoSvg() + '<span>Nexora</span>' });
function userName(u) { return h('a', { class: 'name', href: '#/profile/' + u.id }, nameOf(u)); }
function userRow(u, right) {
  return h('div', { class: 'list-item' }, h('a', { href: '#/profile/' + u.id }, avatar(u, 44)),
    h('div', { class: 'grow' }, h('div', { class: 'ellipsis' }, userName(u)), h('div', { class: 'muted small ellipsis' }, '@' + u.username)), right);
}
async function usersFromIds(ids) { return Promise.all(ids.map(getUser)); }

/* ---------------- auth ---------------- */
function showAuth() {
  stopTimers();
  let mode = 'login';
  const err = h('div', { class: 'small', style: 'color:var(--red);min-height:18px;margin-top:8px' });
  const f = { user: h('input', { type: 'text', name: 'username', placeholder: 'Username or email', autocomplete: 'username' }), name: h('input', { type: 'text', placeholder: 'Username' }),
    email: h('input', { type: 'email', placeholder: 'Email' }), pass: h('input', { type: 'password', name: 'password', placeholder: 'Password', autocomplete: 'current-password' }),
    newPass: h('input', { type: 'password', placeholder: 'Password (min 8 characters)', autocomplete: 'new-password' }) };
  try { f.user.value = localStorage.getItem('nx_last_user') || ''; } catch (e) { /* storage blocked */ }
  const keepBox = h('input', { type: 'checkbox', checked: true });
  const keepRow = h('label', { class: 'keep' }, keepBox, h('span', null, 'Keep me logged in'));
  const submit = h('button', { class: 'btn primary block', onclick: go }, 'Log in');
  const seg = h('div', { class: 'seg', style: 'width:100%' });
  const form = h('div', { class: 'col' });
  let draw = function () {
    seg.replaceChildren(...['login', 'register'].map(m => h('button', { class: mode === m ? 'on' : '', style: 'flex:1', onclick: () => { mode = m; err.textContent = ''; draw(); } }, m === 'login' ? 'Log in' : 'Sign up')));
    form.replaceChildren(...(mode === 'login' ? [f.user, f.pass] : [f.name, f.email, f.newPass]));
    submit.textContent = mode === 'login' ? 'Log in' : 'Create account';
  };
  async function go() {
    err.textContent = ''; submit.setAttribute('disabled', ''); submit.classList.add('loading');
    let r;
    if (mode === 'register') {
      r = await api('register', { username: f.name.value.trim(), email: f.email.value.trim(), password: f.newPass.value });
      if (r.ok) r = await api('login', { usernameOrEmail: f.name.value.trim(), password: f.newPass.value });
    } else r = await api('login', { usernameOrEmail: f.user.value.trim(), password: f.pass.value });
    submit.removeAttribute('disabled'); submit.classList.remove('loading');
    if (!r.ok) { err.textContent = r.error; shake(); return; }
    try { localStorage.setItem('nx_last_user', r.data.username || f.user.value.trim()); } catch (e) { /* storage blocked */ }
    if (keepBox.checked || mode === 'register') {
      try { localStorage.setItem('nx_uid', r.data.id); } catch (e) { /* storage blocked */ }
      const t = await api('issueRememberToken');
      if (t.ok && t.data) { try { localStorage.setItem(TOKEN_KEY, t.data); } catch (e) { /* storage blocked */ } }
    } else { try { localStorage.removeItem('nx_uid'); localStorage.removeItem(TOKEN_KEY); } catch (e) { /* ignore */ } }
    document.querySelector('.auth-split').classList.add('leaving'); await new Promise(z => setTimeout(z, 420)); await startSession(r.data); location.hash = '#/home';
  }
  [f.user, f.name, f.email, f.pass, f.newPass].forEach(i => i.addEventListener('keydown', e => { if (e.key === 'Enter') go(); }));
  draw();
  const label = (t, el) => h('label', { class: 'field' }, h('span', null, t), el);
  var tabs, body;
  function syncAuth() { if (!tabs) return; tabs.dataset.mode = mode; tabs.querySelectorAll('button').forEach(b => b.classList.toggle('on', b.dataset.m === mode)); body.classList.remove('swap'); void body.offsetWidth; body.classList.add('swap'); }
  function shake() { body.classList.remove('shake'); void body.offsetWidth; body.classList.add('shake'); }
  const heading = h('h2'), lead = h('p', { class: 'lead' }), switchEl = h('div', { class: 'auth-switch' });
  const baseDraw = draw;
  draw = function () {
    baseDraw();
    form.replaceChildren(...(mode === 'login' ? [label('Username or email', f.user), label('Password', f.pass), keepRow] : [label('Username', f.name), label('Email', f.email), label('Password', f.newPass)]));
    heading.textContent = mode === 'login' ? 'Welcome back' : 'Create your account';
    lead.textContent = mode === 'login' ? 'Log in to see what your network is up to.' : 'Join to connect with friends and groups.'; syncAuth();
    switchEl.replaceChildren(mode === 'login' ? 'New here? ' : 'Already have an account? ', h('a', { onclick: () => { mode = mode === 'login' ? 'register' : 'login'; err.textContent = ''; Object.values(f).forEach(i => { i.value = ''; }); draw(); } }, mode === 'login' ? 'Create an account' : 'Log in'));
  };
  draw();
  const demo = CONFIG.USE_MOCK && h('div', { class: 'demo-note' }, h('div', { class: 'grow' }, 'Demo mode. Use ', h('b', null, '7ooqa'), ' / ', h('b', null, 'password123'), '. Data stays in this browser.'),
    h('button', { class: 'btn sm', onclick: () => { mode = 'login'; draw(); f.user.value = '7ooqa'; f.pass.value = 'password123'; f.pass.focus(); } }, 'Fill in'));
  tabs = h('div', { class: 'auth-tabs', 'data-mode': 'login' }, h('i', { class: 'ind' }), ...['login', 'register'].map(m => h('button', { 'data-m': m, onclick: () => { if (mode === m) return; mode = m; err.textContent = ''; Object.values(f).forEach(i => { i.value = ''; }); draw(); } }, m === 'login' ? 'Log in' : 'Sign up')));
  body = h('div', { class: 'auth-body' }, heading, lead, form, err, h('div', { style: 'margin-top:6px' }, submit), switchEl);
  const art = h('div', { class: 'auth-art' }, constellation(7, 800, 700, 34, true), h('div', { class: 'hero-logo', html: logoSvg(true) }), brand(),
    h('div', { class: 'copy' }, h('h1', null, ...(LANG === 'ar' ? 'شاهد كيف يرتبط الجميع.' : 'See how everyone is connected.').split(' ').map((w, i) => h('span', { class: 'w', style: '--i:' + i }, w + ' '))), h('p', null, 'Friends, groups and the shortest path between any two people, all in one place.')));
  art.addEventListener('pointermove', e => { const r = art.getBoundingClientRect(); art.style.setProperty('--mx', ((e.clientX - r.left) / r.width - .5).toFixed(3)); art.style.setProperty('--my', ((e.clientY - r.top) / r.height - .5).toFixed(3)); });
  const nativeMode = typeof isNativeApp === 'function' && isNativeApp();
  const hasBuiltInServer = !!(typeof normalizeServerOrigin === 'function' && normalizeServerOrigin(window.NEXORA_MOBILE_ORIGIN));
  let editingServer = nativeMode && !hasBuiltInServer && !getServerOrigin() && !CONFIG.USE_MOCK;
  const serverBox = (nativeMode && !hasBuiltInServer) && h('div', { class: 'mobile-server-box' });
  function renderServerBox() {
    if (!serverBox) return;
    const origin = getServerOrigin();
    if (editingServer) {
      const urlInp = h('input', { type: 'url', placeholder: 'https://your-app.up.railway.app', value: origin || '' });
      const msg = h('div', { class: 'tiny muted', style: 'margin-top:6px' }, 'Enter the Railway URL where your Nexora backend is hosted.');
      serverBox.replaceChildren(
        h('div', { class: 'small', style: 'font-weight:600;margin-bottom:8px' }, 'Backend server'),
        h('div', { class: 'row', style: 'gap:8px' }, urlInp, h('button', { class: 'btn sm primary', type: 'button', onclick: () => {
          const saved = setServerOrigin(urlInp.value);
          if (!saved) { msg.textContent = 'Please enter a valid http(s) URL.'; msg.style.color = 'var(--red)'; return; }
          CONFIG.USE_MOCK = false; editingServer = false; err.textContent = ''; renderServerBox(); toast('Server URL saved', 'ok');
        } }, 'Save')),
        msg,
        h('div', { class: 'row between', style: 'margin-top:8px' },
          h('button', { class: 'btn sm ghost', type: 'button', onclick: () => { CONFIG.USE_MOCK = true; editingServer = false; showAuth(); } }, 'Use Demo Mode'),
          origin ? h('button', { class: 'btn sm ghost', type: 'button', onclick: () => { editingServer = false; renderServerBox(); } }, 'Cancel') : null)
      );
    } else {
      serverBox.replaceChildren(
        h('div', { class: 'row between wrap', style: 'gap:8px' },
          h('span', { class: 'tiny muted ellipsis' }, CONFIG.USE_MOCK ? 'Offline Demo Mode' : 'Server: ' + origin.replace(/^https?:\/\//, '')),
          h('div', { class: 'row', style: 'gap:6px' },
            CONFIG.USE_MOCK && h('button', { class: 'btn sm ghost', type: 'button', onclick: () => { CONFIG.USE_MOCK = false; showAuth(); } }, 'Live server'),
            h('button', { class: 'btn sm ghost', type: 'button', onclick: () => { editingServer = true; renderServerBox(); } }, 'Change')))
      );
    }
  }
  renderServerBox();
  app.replaceChildren(h('div', { class: 'auth-split' }, art,
    h('div', { class: 'auth-form' }, h('button', { class: 'btn sm lang-switch', type: 'button', onclick: () => setLang(LANG === 'ar' ? 'en' : 'ar') }, LANG === 'ar' ? 'English' : 'العربية'), h('div', { class: 'auth' }, h('div', { class: 'brand brand-m', html: logoSvg() + '<span>Nexora</span>' }), tabs, body, demo, serverBox))));
  syncAuth();
}

async function startSession(user) {
  state.me = user; sessionStorage.setItem('uid', user.id);
  try { if (localStorage.getItem('nx_uid') || localStorage.getItem(TOKEN_KEY)) localStorage.setItem('nx_uid', user.id); } catch (e) { /* ignore */ } userCache.set(user.id, Promise.resolve(user));
  const s = await api('getSettings'); state.settings = s.ok ? s.data : null; applyTheme();
  { const L = state.settings && lc(state.settings.language); if ((L === 'ar' || L === 'en') && L !== LANG && !sessionStorage.getItem('nx_lang_sync') && localStorage.getItem('nx_lang') === null) { sessionStorage.setItem('nx_lang_sync', '1'); setLang(L); } }
  state.liked.clear(); state.saved.clear();
}
const PALETTES = [['twitter', 'Twitter', '#1D9BF0', '#1A8CD8'], ['aurora', 'Aurora', '#7262F4', '#4C7BF6'], ['lagoon', 'Lagoon', '#1E7EA0', '#2B9CC4'], ['ocean', 'Ocean', '#2CC8EC', '#3F95FF'], ['emerald', 'Emerald', '#34D399', '#1CBFB5'], ['sunset', 'Sunset', '#F25A80', '#F2843F']];
function setPalette(p) { document.documentElement.dataset.palette = p; try { localStorage.setItem('palette', p); } catch (e) { /* storage blocked */ } }
/* Theme is a front-end-only preference: kept in this browser (localStorage), never sent to the server. */
function getTheme() { try { return localStorage.getItem('theme') || 'dark'; } catch (e) { return 'dark'; } }
function setTheme(t) { try { localStorage.setItem('theme', t); } catch (e) { /* storage blocked */ } applyTheme(); }
function applyTheme() {
  const t = getTheme();
  document.documentElement.dataset.theme = t === 'system' ? (matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark') : (t === 'light' ? 'light' : 'dark');
}
async function logout() {
  let token = null;
  try { token = localStorage.getItem(TOKEN_KEY); localStorage.removeItem(TOKEN_KEY); localStorage.removeItem('nx_uid'); } catch (e) { /* ignore */ }
  if (token) await api('forgetSession', { token });
  await api('logout'); sessionStorage.removeItem('uid'); state.me = null; location.hash = '#/login'; showAuth();
}

/* ---------------- shell ---------------- */
const app = $('#app');
let mainEl, railEl;
const NAV = [['home', 'Home', 'home'], ['explore', 'Explore', 'search'], ['notifications', 'Notifications', 'bell'], ['messages', 'Messages', 'chat'],
  ['friends', 'Friends', 'users'], ['groups', 'Groups', 'group'], ['saved', 'Saved', 'bookmark'], ['profile', 'Profile', 'user'], ['settings', 'Settings', 'gear'], ['moderation', 'Moderation', 'shield']];
const hrefFor = k => k === 'profile' ? '#/profile/' + state.me.id : '#/' + k;

function buildShell() {
  const items = NAV.filter(n => n[0] !== 'profile' || true).map(([k, label, ic]) => h('a', { class: 'nav-item', 'data-k': k, href: hrefFor(k) }, icon(ic), h('span', { class: 'nav-label' }, label),
    (k === 'notifications' || k === 'messages') && h('span', { class: 'badge hidden', 'data-b': k })));
  const me = state.me;
  const side = h('aside', { class: 'side' }, brand(), items,
    h('button', { class: 'btn primary post-btn', onclick: () => { location.hash = '#/home'; setTimeout(() => { const t = $('.composer textarea'); t && t.focus(); }, 80); } }, icon('plus'), h('span', { class: 'nav-label' }, 'New post')),
    h('div', { class: 'spacer' }),
    h('div', { class: 'me-chip' }, h('a', { href: '#/profile/' + me.id }, avatar(me, 36)), h('div', { class: 'chip-text grow' }, h('div', { class: 'name ellipsis' }, nameOf(me)), h('div', { class: 'muted tiny ellipsis' }, '@' + me.username)),
      h('button', { class: 'btn ghost', title: 'Log out', 'aria-label': 'Log out', onclick: logout }, icon('logout'))));
  mainEl = h('main', { class: 'main', id: 'main' }); railEl = h('aside', { class: 'rail' });
  const tab = (k, ic, label) => h('a', { class: 'tab', 'data-k': k, href: hrefFor(k) }, icon(ic), label, (k === 'notifications' || k === 'messages') && h('span', { class: 'badge hidden', 'data-b': k }));
  const more = h('a', { class: 'tab', 'data-k': 'more', onclick: moreSheet }, icon('more'), 'More');
  const tabbar = h('nav', { class: 'tabbar' }, tab('home', 'home', 'Home'), tab('explore', 'search', 'Explore'), tab('messages', 'chat', 'Chats'), tab('notifications', 'bell', 'Alerts'), more);
  app.replaceChildren(h('div', { class: 'shell' }, side, mainEl, railEl), tabbar);
}
function moreSheet() {
  openModal('More', h('div', { class: 'list' }, ...[['profile', 'Profile', 'user'], ['friends', 'Friends', 'users'], ['groups', 'Groups', 'group'], ['saved', 'Saved', 'bookmark'], ['moderation', 'Moderation', 'shield'], ['settings', 'Settings', 'gear']]
    .map(([k, l, ic]) => h('a', { class: 'list-item', href: hrefFor(k), style: 'color:var(--text)', onclick: e => e.target.closest('.overlay').remove() }, icon(ic), l))),
    close => [h('button', { class: 'btn', onclick: () => { close(); logout(); } }, icon('logout'), 'Log out'), h('button', { class: 'btn', onclick: close }, 'Close')]);
}
function setActive() {
  const k = (location.hash.split('/')[1] || 'home');
  document.querySelectorAll('[data-k]').forEach(el => el.classList.toggle('active', el.dataset.k === k || (k === 'profile' && el.dataset.k === 'profile' && location.hash === hrefFor('profile'))));
}
async function refreshBadges() {
  if (!state.me) return;
  const [n, m] = await Promise.all([api('countUnreadNotifications'), api('getUnreadMessageCount')]);
  state.badges.notif = n.ok ? n.data : 0; state.badges.msg = m.ok ? m.data : 0;
  document.querySelectorAll('[data-b]').forEach(b => { const v = state.badges[b.dataset.b === 'messages' ? 'msg' : 'notif']; b.textContent = v > 99 ? '99+' : v; b.classList.toggle('hidden', !v); });
}
function stopTimers() { state.timers.forEach(clearInterval); state.timers = []; }
function every(ms, fn) { state.timers.push(setInterval(fn, ms)); }

/* ---------------- router ---------------- */
const routes = [
  [/^#\/home$/, viewHome], [/^#\/explore$/, () => viewExplore('')], [/^#\/tag\/(.+)$/, m => viewExplore('#' + decodeURIComponent(m[1]))],
  [/^#\/notifications$/, viewNotifications], [/^#\/messages(?:\/(\d+))?$/, m => viewMessages(m[1] ? +m[1] : null)],
  [/^#\/friends$/, viewFriends], [/^#\/groups$/, viewGroups], [/^#\/groups\/(\d+)$/, m => viewGroup(+m[1])], [/^#\/saved$/, viewSaved],
  [/^#\/profile\/(\d+)$/, m => viewProfile(+m[1])], [/^#\/post\/(\d+)$/, m => viewPost(+m[1])], [/^#\/settings$/, viewSettings], [/^#\/moderation$/, viewModeration],
];
async function route() {
  stopTimers();
  if (!state.me) return showAuth();
  if (!mainEl || !mainEl.isConnected) buildShell();
  if (!location.hash || location.hash === '#/login') { location.hash = '#/home'; return; }
  setActive(); window.scrollTo(0, 0);
  mainEl.replaceChildren(spinner());
  for (const [re, fn] of routes) {
    const m = location.hash.match(re);
    if (m) { try { const el = await fn(m); if (el) mainEl.replaceChildren(h('div', { class: 'page' }, el)); } catch (e) { console.error(e); mainEl.replaceChildren(empty('x', 'Something went wrong.')); } break; }
  }
  loadRail(); refreshBadges(); every(20000, refreshBadges);
}
addEventListener('hashchange', route);

let railCache = 0;
async function loadRail() {
  if (!railEl || !railEl.isConnected) return;
  const [tr, rec] = await Promise.all([api('getTrendingHashtags'), api('getRecommendations')]);
  const trend = h('div', { class: 'card' }, h('div', { class: 'card-title' }, 'Trending'),
    ...(tr.ok && tr.data.length ? tr.data.slice(0, 6).map(t => h('a', { class: 'trend', href: '#/tag/' + t.tag }, '#' + t.tag, t.count ? h('small', null, t.count + (t.count === 1 ? ' post' : ' posts')) : null)) : [h('span', { class: 'muted small' }, 'Nothing trending yet.')]));
  const sug = h('div', { class: 'card' }, h('div', { class: 'card-title' }, 'People you may know'));
  const list = h('div', { class: 'list' });
  const rs = rec.ok ? rec.data.slice(0, 4) : [];
  await loadSent();
  const users = await usersFromIds(rs.map(r => r.userId));
  users.forEach((u, i) => list.append(h('div', { class: 'list-item' }, h('a', { href: '#/profile/' + u.id }, avatar(u, 36)),
    h('div', { class: 'grow' }, userName(u), h('div', { class: 'muted tiny' }, `${rs[i].mutualCount} mutual friend${rs[i].mutualCount > 1 ? 's' : ''}`)),
    addFriendBtn(u, 'btn sm'))));
  sug.append(rs.length ? list : h('span', { class: 'muted small' }, 'Add friends to get suggestions.'));
  railEl.replaceChildren(trend, sug);
}

/* ---------------- posts ---------------- */
function linkify(text) {
  return text.split(/(#[\p{L}\p{N}\p{M}_]+)/gu).map(part => part.startsWith('#') && part.length > 1 ? h('a', { href: '#/tag/' + encodeURIComponent(part.slice(1)) }, part) : part);
}
const VIS_ICON = { public: 'globe', friends: 'users', private: 'lock' };
/* custom "who can see this" picker (replaces the ugly native <select>); read the choice with .value */
const VIS_OPTS = [['public', 'Public', 'Anyone can see this post', 'globe'], ['friends', 'Friends', 'Only your friends', 'users'], ['private', 'Only me', 'Only you can see this post', 'lock']];
const visPicker = (initial, inline) => dropPicker(VIS_OPTS, initial, { inline, aria: 'Who can see this post' });
/* nice dropdown used everywhere instead of the browser's <select>. opts = [[value, label, description?, iconName?]]; read .value */
function dropPicker(opts, initial, cfg = {}) {
  let value = opts.some(o => o[0] === initial) ? initial : opts[0][0];
  const root = h('div', { class: 'vpick' + (cfg.inline ? ' inline' : '') + (cfg.end ? ' end' : '') });
  const trig = h('button', { type: 'button', class: 'vp-trig', 'aria-haspopup': 'listbox', 'aria-label': cfg.aria || 'Choose' });
  const menu = h('div', { class: 'vp-menu', role: 'listbox' });
  const onDoc = e => { if (!root.contains(e.target)) close(); };
  function close() { root.classList.remove('open'); document.removeEventListener('click', onDoc); }
  function paint() {
    const cur = opts.find(o => o[0] === value);
    trig.replaceChildren(...(cur[3] ? [icon(cur[3])] : []), h('span', null, cur[1]), h('i', { class: 'vp-caret' }));
    menu.replaceChildren(...opts.map(o => h('button', { type: 'button', role: 'option', class: 'vp-opt' + (o[0] === value ? ' on' : ''), 'aria-selected': String(o[0] === value),
      onclick: e => { e.stopPropagation(); const changed = value !== o[0]; value = o[0]; paint(); close(); if (changed && cfg.onChange) cfg.onChange(value); } },
      ...(o[3] ? [icon(o[3])] : []), h('div', { class: 'grow' }, h('b', null, o[1]), ...(o[2] ? [h('small', null, o[2])] : [])), o[0] === value ? icon('check') : null)));
  }
  trig.onclick = e => { e.stopPropagation(); if (root.classList.contains('open')) return close(); root.classList.add('open'); setTimeout(() => document.addEventListener('click', onDoc)); };
  root.addEventListener('keydown', e => { if (e.key === 'Escape') close(); });
  Object.defineProperty(root, 'value', { get: () => value });
  paint(); root.append(trig, menu); return root;
}

function lightbox(images, start) {
  let i = start;
  const img = h('img', { alt: '' }), close = () => { ov.remove(); document.removeEventListener('keydown', key); };
  const show = () => { img.src = mediaSrc(images[i].mediaUrl); prev.classList.toggle('hidden', images.length < 2); next.classList.toggle('hidden', images.length < 2); };
  const go = d => { i = (i + d + images.length) % images.length; show(); };
  const key = e => { if (e.key === 'Escape') close(); else if (e.key === 'ArrowLeft') go(-1); else if (e.key === 'ArrowRight') go(1); };
  const prev = h('button', { class: 'lb-nav prev', 'aria-label': 'Previous', onclick: e => { e.stopPropagation(); go(-1); } }, icon('back'));
  const next = h('button', { class: 'lb-nav next', 'aria-label': 'Next', onclick: e => { e.stopPropagation(); go(1); } }, icon('back'));
  const ov = h('div', { class: 'lightbox', onclick: close }, h('button', { class: 'lb-close', 'aria-label': 'Close', onclick: close }, icon('x')), prev, img, next);
  document.addEventListener('keydown', key); document.body.append(ov); show();
}
function mediaGrid(items) {
  const imgs = items.filter(m => lc(m.mediaType) === 'image');
  return h('div', { class: 'media n' + Math.min(items.length, 4) }, items.map(m => lc(m.mediaType) === 'video'
    ? h('div', { class: 'tile' }, h('video', { src: mediaSrc(m.mediaUrl), controls: true, preload: 'metadata', playsinline: true }))
    : h('button', { class: 'tile', 'aria-label': 'View photo', onclick: () => lightbox(imgs, imgs.indexOf(m)) }, h('img', { src: mediaSrc(m.mediaUrl), alt: '', loading: 'lazy' }))));
}

/* A shared post, Facebook style: the sharer's entry (with optional caption) wrapping the original post. */
/* clicking the embedded original post opens that post */
function linkToPost(el, id) {
  el.style.cursor = 'pointer';
  el.addEventListener('click', e => { if (e.target.closest('a, button, input, textarea, video, .menu-wrap, .media')) return; location.hash = '#/post/' + id; });
}
function sharedCard(post, onRemove) {
  const inner = postCard({ ...post, sharedBy: null });
  inner.classList.add('embedded'); linkToPost(inner, post.id);
  const mineShare = post.sharedBy === state.me.id;
  const card = h('article', { class: 'post share-entry' });
  const av = h('div'), head = h('div', { class: 'post-head' });
  const main = h('div', { class: 'post-main' });
  const wrap = h('div', { class: 'menu-wrap' });
  if (mineShare) {
    const menuBtn = h('button', { class: 'icon-btn' }, icon('more')); wrap.append(menuBtn);
    menuBtn.onclick = e => {
      e.stopPropagation(); const old = $('.menu', wrap); if (old) return old.remove();
      const m = h('div', { class: 'menu' }, h('button', { class: 'red', onclick: async () => { m.remove(); if (await confirmDialog('Remove this shared post from your profile?', 'Delete') && await act(api('deleteShare', { shareId: post.shareId }), 'Share removed')) { card.remove(); onRemove && onRemove(); } } }, icon('trash'), 'Delete share'));
      wrap.append(m); setTimeout(() => document.addEventListener('click', () => m.remove(), { once: true }));
    };
  }
  getUser(post.sharedBy).then(u => {
    av.replaceWith(h('a', { href: '#/profile/' + u.id }, avatar(u, 42)));
    head.replaceChildren(userName(u), h('span', { class: 'handle' }, '@' + u.username), h('span', { class: 'time' }, '· ' + timeAgo(post.sharedAt)), wrap);
  });
  main.append(head, ...(post.shareContent ? [h('div', { class: 'post-body' }, linkify(post.shareContent))] : []), inner);
  card.append(av, main);
  return card;
}

function postCard(post, onRemove) {
  if (post.sharedBy && post.shareContent === HIDDEN_SHARE) return h('div', { class: 'hidden' });
  if (post.sharedBy) return sharedCard(post, onRemove);
  const refM = (post.content || '').match(SHARE_TAG), refId = refM ? +refM[1] : null;
  const id = post.id;
  if (post.likedByMe) state.liked.add(id); if (post.savedByMe) state.saved.add(id);
  let likeCount = post.likeCount || 0, commentCount = post.commentCount || 0, shareCount = post.shareCount || 0, sharedByMe = !!post.sharedByMe;
  const mine = post.authorId === state.me.id;
  const card = h('article', { class: 'post' });
  const main = h('div', { class: 'post-main' }), head = h('div', { class: 'post-head' }), av = h('div');
  const body = h('div', { class: 'post-body', hidden: !postText(post.content) }, linkify(postText(post.content)));
  const likeBtn = h('button', { class: 'act', onclick: toggleLike });
  const cmtBtn = h('button', { class: 'act', onclick: toggleComments });
  const saveBtn = h('button', { class: 'act', onclick: toggleSave });
  const shareBtn = h('button', { class: 'act', title: 'Share to your profile', onclick: share });
  let commentsBox = null;

  function paint() {
    const liked = state.liked.has(id), saved = state.saved.has(id);
    likeBtn.className = 'act' + (liked ? ' liked' : ''); likeBtn.replaceChildren(icon('heart', liked), String(likeCount || ''));
    cmtBtn.replaceChildren(icon('chat'), String(commentCount || ''));
    saveBtn.className = 'act right' + (saved ? ' saved' : ''); saveBtn.replaceChildren(icon('bookmark', saved));
    shareBtn.className = 'act' + (sharedByMe ? ' shared' : ''); shareBtn.title = sharedByMe ? 'Undo share' : 'Share to your profile';
    shareBtn.replaceChildren(icon('share'), String(shareCount || ''));
  }
  async function toggleLike() {
    if (state.liked.has(id)) { const r = await act(api('unlikePost', { postId: id })); if (r !== undefined) { state.liked.delete(id); likeCount = Math.max(0, likeCount - 1); } }
    else { const r = await act(api('likePost', { postId: id })); if (r !== undefined) { state.liked.add(id); if (r === true) likeCount++; } }
    paint();
  }
  async function toggleSave() {
    if (state.saved.has(id)) { if (await act(api('unsavePost', { postId: id })) !== undefined) state.saved.delete(id); }
    else if (await act(api('savePost', { postId: id }), 'Saved') !== undefined) state.saved.add(id);
    paint();
  }
  async function toggleComments() {
    if (commentsBox) { commentsBox.remove(); commentsBox = null; return; }
    const box = commentsBox = h('div', { class: 'comments' }, spinner()); main.append(box);
    const list = h('div'), input = h('input', { type: 'text', placeholder: 'Write a comment...' });
    const picker = h('input', { type: 'file', accept: 'image/*', class: 'hidden' });
    const preview = h('div', { class: 'c-prev', hidden: true });
    const sendBtn = h('button', { class: 'btn primary sm', onclick: send }, 'Send');
    let pic = null, sending = false;
    const drawPic = () => {
      preview.replaceChildren(...(pic ? [h('div', { class: 'c-thumb' }, h('img', { src: pic.url, alt: '' }),
        h('button', { class: 'rm', type: 'button', title: 'Remove photo', 'aria-label': 'Remove photo', onclick: () => { URL.revokeObjectURL(pic.url); pic = null; drawPic(); } }, icon('x')))] : []));
      preview.hidden = !pic;
    };
    const setPic = f => {
      if (!f) return;
      if (mediaKind(f) !== 'image') return toast('Only photos can be added to a comment.', 'err');
      if (f.size > UPLOAD_LIMITS.image) return toast(`${f.name} is too large (${UPLOAD_LIMITS.image >> 20} MB maximum).`, 'err');
      if (pic) URL.revokeObjectURL(pic.url);
      pic = { file: f, url: URL.createObjectURL(f) }; drawPic();
    };
    async function send() {
      const v = input.value.trim(); if ((!v && !pic) || sending) return;
      sending = true; sendBtn.disabled = true;
      try {
        let content = v;
        if (pic) {
          const up = await uploadFile(pic.file);
          if (!up.ok) { toast(up.error, 'err'); return; }
          content = (v ? v + '\n' : '') + `[img:${up.data.url}]`;
        }
        const c = await act(api('addComment', { postId: id, content })); if (!c) return;
        input.value = ''; if (pic) { URL.revokeObjectURL(pic.url); pic = null; drawPic(); }
        commentCount++; paint(); list.append(await commentRow(c));
      } finally { sending = false; sendBtn.disabled = false; }
    }
    input.addEventListener('keydown', e => { if (e.key === 'Enter') send(); });
    input.addEventListener('paste', e => { const f = [...(e.clipboardData ? e.clipboardData.files : [])].find(x => mediaKind(x) === 'image'); if (f) { e.preventDefault(); setPic(f); } });
    picker.onchange = () => { setPic(picker.files[0]); picker.value = ''; };
    box.addEventListener('dragover', e => { e.preventDefault(); box.classList.add('drag'); });
    box.addEventListener('dragleave', e => { if (!box.contains(e.relatedTarget)) box.classList.remove('drag'); });
    box.addEventListener('drop', e => { e.preventDefault(); box.classList.remove('drag'); setPic(e.dataTransfer.files[0]); });
    const rows = await api('getComments', { postId: id, page: 0 });
    for (const c of rows.ok ? rows.data : []) list.append(await commentRow(c));
    box.replaceChildren(list, h('div', { class: 'c-compose' },
      h('div', { class: 'row', style: 'margin-top:8px' }, input,
        h('button', { class: 'icon-btn', type: 'button', title: 'Add a photo (or drag one here)', 'aria-label': 'Add a photo', onclick: () => picker.click() }, icon('image')), sendBtn),
      preview, picker));
  }
  async function commentRow(c) {
    const u = await getUser(c.authorId);
    const raw = c.content || '', pm = raw.match(IMG_TAG), text = raw.replace(IMG_TAG, '').trim();
    const row = h('div', { class: 'comment' }, avatar(u, 30), h('div', { class: 'grow' },
      h('div', { class: 'bubble-c' }, h('div', null, userName(u)), text && h('div', { style: 'white-space:pre-wrap;word-wrap:break-word' }, text)),
      pm && h('button', { class: 'c-img', type: 'button', 'aria-label': 'View photo', onclick: () => lightbox([{ mediaUrl: pm[1] }], 0) }, h('img', { src: mediaSrc(pm[1]), alt: '', loading: 'lazy' })),
      h('div', { class: 'c-meta', title: fullDate(c.createdAt) }, timeAgo(c.createdAt) + ' · ' + fullDate(c.createdAt))),
      (c.authorId === state.me.id || mine) && h('button', { class: 'icon-btn', title: 'Delete', onclick: async () => { if (await act(api('deleteComment', { commentId: c.id }))) { row.remove(); commentCount = Math.max(0, commentCount - 1); paint(); } } }, icon('trash')));
    return row;
  }
  function share() {
    const ta = h('textarea', { placeholder: 'Say something about this... (optional)', maxlength: 10000 });
    const who = h('div', { class: 'sh-who' }, avatar(state.me, 40), h('div', null, h('b', null, nameOf(state.me)), h('div', { class: 'muted tiny' }, 'Share to your profile')));
    const snippet = postText(post.content);
    const info = h('div', { class: 'sh-info' }, h('b', null, ''), snippet && h('div', { class: 'sh-text' }, snippet.length > 160 ? snippet.slice(0, 160) + '…' : snippet));
    const prevBox = h('div', { class: 'sh-preview' }, info);
    getUser(post.authorId).then(u => { info.firstChild.textContent = nameOf(u); });
    (post.media ? Promise.resolve({ ok: true, data: post.media }) : api('getPostMedia', { postId: id })).then(r => {
      const m = r.ok && r.data.find(x => lc(x.mediaType) === 'image'); if (m) prevBox.prepend(h('img', { class: 'sh-thumb', src: mediaSrc(m.mediaUrl), alt: '' }));
    });
    openModal('Share post', h('div', { class: 'col' }, who, ta, prevBox), close => [
      h('button', { class: 'btn', onclick: async () => { try { await navigator.clipboard.writeText(postLink(id)); toast('Link copied', 'ok'); } catch (e) { toast(postLink(id)); } } }, 'Copy link'),
      navigator.share && h('button', { class: 'btn', onclick: () => navigator.share({ title: 'Nexora', text: snippet.slice(0, 100), url: postLink(id) }).catch(() => {}) }, 'More…'),
      h('button', { class: 'btn', onclick: close }, 'Cancel'),
      h('button', { class: 'btn primary', onclick: async () => {
        const target = refId || id, cap = ta.value.trim();
        // the share is a NEW post of mine (own likes, comments and shares), pointing at the original
        const np = await act(api('createPost', { content: (cap ? cap + '\n' : '') + `[share:${target}]`, visibility: 'public' }), 'Shared to your profile');
        if (!np) return;
        api('sharePost', { postId: target, content: HIDDEN_SHARE });   // only bumps the original's share counter + notifies its author
        sharedByMe = true; shareCount++; paint(); close();
        document.dispatchEvent(new CustomEvent('nx:shared', { detail: np }));
      } }, 'Share now')]);
  }

  const menuItems = mine ? [
    ['Edit', 'edit', editPost], ['Change visibility', 'globe', changeVis], ['Delete', 'trash', del, true]]
    : [['Report post', 'flag', () => reportDialog('post', id), true]];
  async function editPost() {
    const ta = h('textarea', null, postText(post.content));
    openModal('Edit post', ta, close => [h('button', { class: 'btn', onclick: close }, 'Cancel'), h('button', { class: 'btn primary', onclick: async () => { const p = await act(api('editPost', { postId: id, content: (ta.value.trim() + (refId ? `\n[share:${refId}]` : '')).trim() || NO_TEXT })); if (p) { post.content = p.content; body.hidden = !postText(p.content); body.replaceChildren(...linkify(postText(p.content))); close(); } } }, 'Save')]);
  }
  function changeVis() {
    const sel = visPicker(lc(post.visibility), true);
    openModal('Who can see this post?', sel, close => [h('button', { class: 'btn', onclick: close }, 'Cancel'), h('button', { class: 'btn primary', onclick: async () => { const p = await act(api('changePostVisibility', { postId: id, visibility: sel.value })); if (p) { post.visibility = sel.value; close(); toast('Visibility updated', 'ok'); } } }, 'Save')]);
  }
  async function del() { if (await confirmDialog('This post and its comments will be deleted.', 'Delete')) { if (await act(api('deletePost', { postId: id }), 'Post deleted')) { card.remove(); onRemove && onRemove(); } } }

  const menuBtn = h('button', { class: 'icon-btn' }, icon('more'));
  const wrap = h('div', { class: 'menu-wrap' }, menuBtn);
  menuBtn.onclick = e => {
    e.stopPropagation(); const old = $('.menu', wrap); if (old) return old.remove();
    const m = h('div', { class: 'menu' }, menuItems.map(([l, ic, fn, red]) => h('button', { class: red ? 'red' : '', onclick: () => { m.remove(); fn(); } }, icon(ic), l)));
    wrap.append(m); setTimeout(() => document.addEventListener('click', () => m.remove(), { once: true }));
  };

  let addBtn = null;
  if (post.suggested && !mine && !state.friendIds.has(Number(post.authorId))) {   // friends: no button at all
    let state_ = (post.requested || state.sentTo.has(Number(post.authorId))) ? 'sent' : 'none';
    addBtn = h('button', { class: 'btn sm primary add-friend' });
    const paintAdd = () => {
      addBtn.className = 'btn sm add-friend' + (state_ === 'none' ? ' primary' : '');
      if (state_ === 'friend') { state.friendIds.add(Number(post.authorId)); addBtn.remove(); return; }
      addBtn.replaceChildren(icon(state_ === 'none' ? 'plus' : 'check'), { none: 'Add friend', sent: 'Requested' }[state_] || 'Add friend');
      addBtn.disabled = state_ !== 'none';
    };
    addBtn.onclick = async e => {
      e.stopPropagation();
      const d = await act(api('addFriend', { friendId: post.authorId }), 'Friend request sent');
      if (d) { state_ = d.status && lc(d.status) === 'accepted' ? 'friend' : 'sent'; if (state_ === 'sent') state.sentTo.add(Number(post.authorId)); paintAdd(); }
    };
    addBtn.onclick = lockClick(addBtn, addBtn.onclick);
    paintAdd();
  }
  getUser(post.authorId).then(u => {
    const vis = lc(post.visibility);
    av.replaceWith(h('a', { href: '#/profile/' + u.id }, avatar(u, 42)));
    head.replaceChildren(userName(u), h('span', { class: 'handle' }, '@' + u.username), h('span', { class: 'time' }, '· ' + timeAgo(post.createdAt)),
      ...(vis && vis !== 'public' ? [h('span', { class: 'vis', title: vis, html: `<span class="ic" style="width:14px;height:14px"><svg viewBox="0 0 24 24">${ICONS[VIS_ICON[vis]] || ''}</svg></span>` })] : []), ...(addBtn ? [addBtn] : []), wrap);
  });
  const mediaBox = h('div');
  (post.media ? Promise.resolve({ ok: true, data: post.media }) : api('getPostMedia', { postId: id })).then(r => { if (r.ok && r.data.length) mediaBox.replaceWith(mediaGrid(r.data)); });
  const embedBox = refId ? h('div', { class: 'share-embed-slot' }, h('div', { class: 'muted small' }, 'Loading shared post...')) : null;
  if (refId) api('getPost', { postId: refId }).then(r => {
    if (!r.ok) return embedBox.replaceChildren(h('div', { class: 'muted small' }, 'This shared post is no longer available.'));
    const inner = postCard({ ...r.data, sharedBy: null }); inner.classList.add('embedded', 'share-embed'); linkToPost(inner, r.data.id); embedBox.replaceChildren(inner);
  });
  main.append(head, body, ...(embedBox ? [embedBox] : []), mediaBox, h('div', { class: 'post-actions' }, likeBtn, cmtBtn, shareBtn, saveBtn));
  card.append(av, main);
  paint();
  // Some list endpoints return posts without the counters: load the real numbers so they always show.
  if (post.likeCount === undefined || post.commentCount === undefined) {
    api('getPost', { postId: id }).then(async r => {
      const d = r.ok && r.data ? r.data : {};
      if (d.likeCount !== undefined) likeCount = d.likeCount;
      if (d.shareCount !== undefined) shareCount = d.shareCount;
      sharedByMe = !!d.sharedByMe || sharedByMe;
      if (d.likedByMe) state.liked.add(id); if (d.savedByMe) state.saved.add(id);
      if (d.commentCount !== undefined) commentCount = d.commentCount;
      else { const c = await api('getComments', { postId: id, page: 0 }); if (c.ok) commentCount = c.data.length; }
      paint();
    });
  }
  return card;
}

async function reportDialog(kind, id) {
  const reason = dropPicker(['spam', 'harassment', 'hate_speech', 'violence', 'nudity', 'other'].map(r => [r, r[0].toUpperCase() + r.slice(1).replace('_', ' ')]), 'spam', { inline: true, aria: 'Reason' });
  const details = h('textarea', { placeholder: 'Details (optional)', maxlength: 2000 });
  openModal(kind === 'post' ? 'Report post' : 'Report user', h('div', { class: 'col' }, reason, details), close => [h('button', { class: 'btn', onclick: close }, 'Cancel'),
    h('button', { class: 'btn danger', onclick: async () => { const r = await act(api(kind === 'post' ? 'reportPost' : 'reportUser', kind === 'post' ? { postId: id, reason: reason.value, details: details.value } : { userId: id, reason: reason.value, details: details.value }), 'Report sent'); if (r) close(); } }, 'Report')]);
}

function pagedList(fetchPage, render, emptyEl) {
  const box = h('div', { class: 'plist' }), more = h('button', { class: 'btn block hidden', style: 'margin-top:12px' }, 'Load more');
  let p = 0, any = false;
  async function load() {
    const items = await fetchPage(p++);
    if (p === 1 && !items.length) { box.replaceChildren(emptyEl); return; }
    for (const it of items) { any = true; box.append(await render(it)); }
    more.classList.toggle('hidden', items.length < PAGE);
  }
  more.onclick = load; box.append(spinner());
  load().then(() => { if (!any && !box.querySelector('.empty')) box.replaceChildren(emptyEl); else $('.spinner', box) && $('.spinner', box).remove(); });
  return h('div', null, box, more);
}
const postsPager = (method, args) => pagedList(async p => { const r = await api(method, { ...args, page: p }); return r.ok ? r.data : []; }, post => postCard(post), empty('chat', 'No posts here yet.'));

async function viewPost(id) {
  const r = await api('getPost', { postId: id });
  if (!r.ok) return empty('x', r.error);
  return h('div', null, h('div', { class: 'page-title' }, h('button', { class: 'icon-btn', 'aria-label': 'Back', onclick: () => history.length > 1 ? history.back() : (location.hash = '#/home') }, icon('back')), 'Post'), postCard(r.data));
}

/* ---------------- composer (feed + own profile) ---------------- */
function composerBox(onPosted, opts = {}) {
  const MAX = 10000, MAX_FILES = 10;
  let files = [], busy = false;
  const basePh = opts.placeholder || "What's happening? Use #hashtags";
  const ta = h('textarea', { placeholder: basePh, maxlength: MAX, rows: 1, 'aria-label': 'Write a post' });
  const previews = h('div', { class: 'previews' });
  const picker = h('input', { type: 'file', accept: 'image/*,video/*', multiple: true, class: 'hidden' });
  const defVis = lc(state.settings && state.settings.postVisibility) || 'public';
  const vis = visPicker(defVis);
  const ring = h('span', { class: 'cmp-ring', 'aria-hidden': 'true' });
  const count = h('span', { class: 'cmp-count' });
  const btn = h('button', { class: 'btn primary', disabled: true, onclick: submit }, 'Post');

  function sync() {
    const n = ta.value.length;
    ta.style.height = 'auto'; ta.style.height = Math.min(ta.scrollHeight, 320) + 'px';
    ring.style.setProperty('--p', Math.min(1, n / MAX).toFixed(3));
    ring.style.visibility = n ? 'visible' : 'hidden';
    ring.classList.toggle('warn', n > MAX * .9);
    count.textContent = n > MAX * .9 ? String(MAX - n) : '';
    btn.disabled = busy || (!ta.value.trim() && !files.length);   // a caption is optional when photos/videos are attached
    ta.placeholder = files.length ? 'Add a caption (optional)...' : basePh;
  }
  function drawPreviews() {
    previews.replaceChildren(...files.map((f, i) => h('div', { class: 'preview' },
      f.kind === 'video' ? h('video', { src: f.url, muted: true, preload: 'metadata' }) : h('img', { src: f.url, alt: '' }),
      f.kind === 'video' && h('span', { class: 'vtag' }, 'Video'),
      h('button', { class: 'rm', title: 'Remove', 'aria-label': 'Remove', onclick: () => { URL.revokeObjectURL(f.url); files.splice(i, 1); drawPreviews(); } }, icon('x')))));
    sync();
  }
  function addFiles(list) {
    for (const f of list) {
      const kind = mediaKind(f);
      if (!kind) { toast(f.name + ': only images and videos are supported.', 'err'); continue; }
      if (f.size > UPLOAD_LIMITS[kind]) { toast(`${f.name} is too large (${UPLOAD_LIMITS[kind] >> 20} MB maximum).`, 'err'); continue; }
      if (files.length >= MAX_FILES) { toast('A post can have 10 files at most.', 'err'); break; }
      files.push({ file: f, kind, url: URL.createObjectURL(f) });
    }
    drawPreviews();
  }
  async function submit() {
    const text = ta.value.trim();
    if ((!text && !files.length) || busy) return;
    busy = true; btn.classList.add('loading'); btn.disabled = true;
    try {
      const ups = await Promise.all(files.map(f => uploadFile(f.file)));    // upload first, so a failed upload keeps your draft
      const bad = ups.find(u => !u.ok);
      if (bad) { toast(bad.error, 'err'); return; }
      const p = await act(api('createPost', { content: text || NO_TEXT, visibility: vis.value }));
      if (!p) return;
      const media = [];
      for (const u of ups) {
        const m = await api('addPostMedia', { postId: p.id, url: u.data.url, type: u.data.type });
        if (m.ok) media.push(m.data); else toast(m.error, 'err');
      }
      p.media = media;
      files.forEach(f => URL.revokeObjectURL(f.url)); files = []; drawPreviews();
      ta.value = '';
      toast('Posted', 'ok');
      onPosted && onPosted(p);
    } finally { busy = false; btn.classList.remove('loading'); sync(); }
  }

  ta.addEventListener('input', sync);
  ta.addEventListener('keydown', e => { if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') submit(); });
  ta.addEventListener('paste', e => { const fs = [...(e.clipboardData ? e.clipboardData.files : [])].filter(f => mediaKind(f)); if (fs.length) { e.preventDefault(); addFiles(fs); } });
  picker.onchange = () => { addFiles(picker.files); picker.value = ''; };

  const root = h('div', { class: 'composer' }, avatar(state.me, 44),
    h('div', { class: 'cmp-body' }, ta, previews,
      h('div', { class: 'cmp-bar' },
        h('button', { class: 'cmp-tool', title: 'Add photos or videos', onclick: () => picker.click() }, icon('image'), h('span', { class: 'lbl' }, 'Photo / Video')),
        vis, h('span', { class: 'cmp-spacer' }), count, ring, btn), picker));
  root.addEventListener('dragover', e => { e.preventDefault(); root.classList.add('drag'); });
  root.addEventListener('dragleave', () => root.classList.remove('drag'));
  root.addEventListener('drop', e => { e.preventDefault(); root.classList.remove('drag'); addFiles(e.dataTransfer.files); });
  sync();
  return root;
}

/* ---------------- home ---------------- */
async function viewHome() {
  const wrap = h('div');
  const feed = h('div', { class: 'stack' });
  wrap.append(h('div', { class: 'page-title' }, 'Home'),
    composerBox(p => { const e = $('.empty', feed); e && e.remove(); feed.prepend(postCard(p)); }), feed);
  feed.append(spinner());
  const onShared = e => { if (!wrap.isConnected) return document.removeEventListener('nx:shared', onShared); const em = $('.empty', feed); em && em.remove(); const old = $('.spinner', feed); if (!old) feed.prepend(postCard(e.detail)); };
  document.addEventListener('nx:shared', onShared);
  // Backend has no "feed" endpoint: build it from me + friends + people I follow.
  const me = state.me.id;
  const [fr, fo] = await Promise.all([api('getFriends', { userId: me }), api('getFollowing', { userId: me })]);
  state.friendIds = new Set((fr.ok ? fr.data : []).map(Number));
  const ids = [...new Set([me, ...(fr.ok ? fr.data : []), ...(fo.ok ? fo.data : [])].map(Number))].slice(0, 30);
  const batches = await Promise.all(ids.map(i => api('getUserPosts', { authorId: i, page: 0 })));
  const seen = new Set(), posts = [];
  batches.forEach(b => (b.ok ? b.data : []).forEach(p => { const k = p.shareId ? 's' + p.shareId : 'p' + p.id; if (!seen.has(k)) { seen.add(k); posts.push(p); } }));
  posts.sort((a, b) => parseDate(b.sortAt || b.createdAt) - parseDate(a.sortAt || a.createdAt));
  const sug = await suggestedPosts(new Set(ids));
  feed.replaceChildren(
    ...posts.slice(0, 50).map(p => postCard(p)),
    ...(!posts.length && !sug.length ? [empty('home', 'Your feed is empty. Add friends or follow people to see their posts.')] : []),
    ...(sug.length ? [h('div', { class: 'section-title suggest-title' }, 'Suggested for you'), ...sug.map(p => postCard(p))] : []));
  return wrap;
}

/* Public posts from people you are not connected to yet, each with an "Add friend" button.
   Sources (the backend has no discover endpoint): trending hashtags, friends-of-friends, and, for a brand-new
   network, people found by name. Everything is limited to what the viewer is allowed to see. */
/* one source of truth for "request already sent", so every Add/Requested button agrees */
async function loadSent() { const r = await api('getSentRequests', { page: 0 }); state.sentTo = new Set((r.ok ? r.data : []).map(x => Number(x.toId))); }
function addFriendBtn(u, cls) {
  const b = h('button', { class: cls || 'btn sm' });
  const paint = () => { const sent = state.sentTo.has(Number(u.id)); b.textContent = sent ? 'Requested' : 'Add'; b.disabled = sent; };
  b.onclick = lockClick(b, async () => { if (await act(api('addFriend', { friendId: u.id }), 'Request sent')) { state.sentTo.add(Number(u.id)); paint(); } });
  paint(); return b;
}
async function suggestedPosts(skip) {
  const me = state.me.id;
  const [tr, rec, sent] = await Promise.all([api('getTrendingHashtags'), api('getRecommendations'), api('getSentRequests', { page: 0 })]);
  const requested = new Set((sent.ok ? sent.data : []).map(r => Number(r.toId)));
  state.sentTo = new Set(requested);
  const found = [];
  const take = list => list.forEach(p => { if (!p.sharedBy && p.authorId !== me && !skip.has(Number(p.authorId)) && !state.friendIds.has(Number(p.authorId))) found.push(p); });
  const tagRes = await Promise.all((tr.ok ? tr.data : []).slice(0, 6).map(t => api('searchByHashtag', { tag: t.tag, page: 0 })));
  tagRes.forEach(r => take(r.ok ? r.data : []));
  let people = [...new Set((rec.ok ? rec.data : []).map(r => r.userId))].filter(i => !skip.has(Number(i)) && !state.friendIds.has(Number(i))).slice(0, 8);
  if (new Set(found.map(p => p.authorId)).size + people.length < 6) {
    const byName = await Promise.all(['a', 'e', 'm', 's', 'o', 'n', 'h', 'k'].map(l => api('searchUsers', { prefix: l })));
    byName.forEach(r => (r.ok ? r.data : []).forEach(u => { if (u.id !== me && !skip.has(Number(u.id)) && !state.friendIds.has(Number(u.id)) && !people.includes(u.id)) people.push(u.id); }));
    people = people.slice(0, 14);
  }
  const userRes = await Promise.all(people.map(i => api('getUserPosts', { authorId: i, page: 0 })));
  userRes.forEach(r => take(r.ok ? r.data.slice(0, 3) : []));
  const seen = new Set();
  return found.filter(p => !seen.has(p.id) && seen.add(p.id))
    .sort((x, y) => parseDate(y.createdAt) - parseDate(x.createdAt)).slice(0, 30)
    .map(p => ({ ...p, suggested: true, requested: requested.has(Number(p.authorId)) }));
}

/* ---------------- explore ---------------- */
async function viewExplore(initial) {
  const input = h('input', { type: 'text', placeholder: 'Search people, or #hashtag', value: initial });
  const out = h('div', { style: 'margin-top:14px' });
  let t;
  async function run() {
    const q = input.value.trim(); out.replaceChildren(spinner());
    if (!q) { const tr = await api('getTrendingHashtags'); out.replaceChildren(h('div', { class: 'card' }, h('div', { class: 'card-title' }, 'Trending'), h('div', { class: 'row wrap' }, ...(tr.ok ? tr.data.map(x => h('a', { class: 'chip', href: '#/tag/' + x.tag }, '#' + x.tag)) : [])))); return; }
    if (q.startsWith('#')) { const r = await api('searchByHashtag', { tag: q, page: 0 }); if (!r.ok) return out.replaceChildren(empty('x', r.error)); out.replaceChildren(...(r.data.length ? r.data.map(p => postCard(p)) : [empty('search', 'No posts with ' + q)])); return; }
    const r = await api('searchUsers', { prefix: q }); const us = r.ok ? r.data.filter(u => u.id !== state.me.id) : [];
    out.replaceChildren(us.length ? h('div', { class: 'card list' }, ...us.map(u => userRow(u, h('a', { class: 'btn sm', href: '#/profile/' + u.id }, 'View')))) : empty('search', 'No users found.'));
  }
  input.addEventListener('input', () => { clearTimeout(t); t = setTimeout(run, 250); });
  setTimeout(run, 0);
  return h('div', null, h('div', { class: 'page-title' }, 'Explore'), input, out);
}

/* ---------------- profile ---------------- */
async function viewProfile(id) {
  const r = await api('getProfile', { userId: id });
  if (!r.ok) return empty('x', r.error);
  const u = r.data; userCache.set(id, Promise.resolve(u));
  const me = state.me.id, isMe = id === me;
  const [fr, fol, fing] = await Promise.all([api('getFriends', { userId: id }), api('getFollowers', { userId: id }), api('getFollowing', { userId: id })]);
  const friends = fr.ok ? fr.data : [], followers = fol.ok ? fol.data : [], following = fing.ok ? fing.data : [];
  const [c1, c2] = AV_COLORS[u.id % AV_COLORS.length];
  const joined = u.createdAt && !isNaN(parseDate(u.createdAt)) ? parseDate(u.createdAt).toLocaleDateString(LOC, { month: 'long', year: 'numeric' }) : '';

  const bar = h('div', { class: 'page-title profile-bar' },
    h('button', { class: 'icon-btn', 'aria-label': 'Back', onclick: () => history.length > 1 ? history.back() : (location.hash = '#/home') }, icon('back')),
    h('div', { class: 'grow' }, h('div', { class: 'bar-name ellipsis' }, nameOf(u)), h('div', { class: 'muted tiny' }, '@' + u.username)));
  const cover = h('div', { class: 'cover' }, constellation(id, 600, 150, 16, 'lite'));
  const actions = h('div', { class: 'row wrap actions' });
  const badges = [isMe && 'You', !isMe && following.includes(me) && 'Follows you'].filter(Boolean).map(t => h('span', { class: 'tag' }, t));
  const head = h('div', { class: 'profile-head' },
    h('div', { class: 'row between', style: 'align-items:flex-end' }, h('div', { class: 'av-pop' }, avatar(u, 104)), actions),
    h('div', { class: 'who' }, h('h2', null, nameOf(u)), ...badges),
    h('div', { class: 'meta muted' }, '@' + u.username, joined && h('span', null, ' · Joined ' + joined)),
    clean(u.bio) && h('p', { class: 'bio' }, clean(u.bio)));

  let connection = null;
  if (isMe) {
    actions.append(h('button', { class: 'btn', onclick: () => editProfileDialog(u) }, icon('edit'), 'Edit profile'), h('a', { class: 'btn', href: '#/settings' }, icon('gear'), 'Settings'));
  } else {
    let relation = friends.includes(me) ? 'friend' : null, reqId = null, isFollowing = followers.includes(me);
    if (!relation) {
      const [pend, sent] = await Promise.all([api('getPendingRequests', { page: 0 }), api('getSentRequests', { page: 0 })]);
      const rin = (pend.ok ? pend.data : []).find(x => x.fromId === id), rout = (sent.ok ? sent.data : []).find(x => x.toId === id);
      if (rin) { relation = 'incoming'; reqId = rin.id; } else if (rout) { relation = 'outgoing'; reqId = rout.id; } else relation = 'none';
    }
    const friendBtn = h('button', { class: 'btn' }), followBtn = h('button', { class: 'btn' });
    const paint = () => {
      friendBtn.className = 'btn ' + (relation === 'none' || relation === 'incoming' ? 'primary' : '');
      friendBtn.replaceChildren(icon(['friend', 'outgoing'].includes(relation) ? 'check' : 'plus'), { friend: 'Friends', none: 'Add friend', outgoing: 'Requested', incoming: 'Accept request' }[relation]);
      followBtn.className = 'btn' + (isFollowing ? ' soft' : '');
      followBtn.replaceChildren(isFollowing ? 'Following' : 'Follow');
    };
    friendBtn.onclick = async () => {
      if (relation === 'none') { const d = await act(api('addFriend', { friendId: id })); if (d) { relation = d.status && lc(d.status) === 'accepted' ? 'friend' : 'outgoing'; reqId = d.id; } }
      else if (relation === 'outgoing') { if (await act(api('cancelFriendRequest', { requestId: reqId }))) relation = 'none'; }
      else if (relation === 'incoming') { if (await act(api('acceptFriendRequest', { requestId: reqId }), 'You are now friends')) relation = 'friend'; }
      else if (relation === 'friend' && await confirmDialog('Remove ' + nameOf(u) + ' from your friends?', 'Remove')) { if (await act(api('removeFriend', { friendId: id }))) relation = 'none'; }
      paint();
    };
    followBtn.onclick = async () => { if (isFollowing) { if (await act(api('unfollowUser', { targetId: id })) !== undefined) isFollowing = false; } else if (await act(api('followUser', { targetId: id })) !== undefined) isFollowing = true; paint(); };
    const msg = h('button', { class: 'btn', onclick: async () => { const c = await act(api('openChat', { otherUserId: id })); if (c) location.hash = '#/messages/' + c.id; } }, icon('chat'), 'Message');
    const menuBtn = h('button', { class: 'icon-btn' }, icon('more')), mw = h('div', { class: 'menu-wrap' }, menuBtn);
    menuBtn.onclick = e => { e.stopPropagation(); const old = $('.menu', mw); if (old) return old.remove();
      const m = h('div', { class: 'menu' }, h('button', { onclick: () => { m.remove(); reportDialog('user', id); } }, icon('flag'), 'Report user'),
        h('button', { class: 'red', onclick: async () => { m.remove(); if (await confirmDialog('Blocking removes any friendship and follows, and you will no longer see each other.', 'Block')) { if (await act(api('blockUser', { targetId: id }), 'User blocked')) location.hash = '#/home'; } } }, icon('block'), 'Block user'));
      mw.append(m); setTimeout(() => document.addEventListener('click', () => m.remove(), { once: true })); };
    friendBtn.onclick = lockClick(friendBtn, friendBtn.onclick); followBtn.onclick = lockClick(followBtn, followBtn.onclick);
    actions.append(friendBtn, followBtn, msg, mw); paint();

    // graph insight: shortest path + mutual friends
    const [mut, path] = await Promise.all([api('getMutualFriends', { a: me, b: id }), api('getShortestPath', { fromId: me, toId: id })]);
    const mutual = mut.ok ? mut.data : [], p = path.ok ? path.data : [];
    if (mutual.length || p.length > 2 || relation === 'friend') {
      connection = h('div', { class: 'connection' }, h('div', { class: 'card-title' }, 'How you\'re connected'));
      if (p.length) {
        const us = await usersFromIds(p);
        connection.append(h('div', { class: 'hops' }, ...us.flatMap((x, i) => [i ? h('div', { class: 'link', style: `--i:${i}` }) : null,
          h('div', { class: 'hop' + (i === us.length - 1 ? ' end' : ''), style: `--i:${i}` }, h('a', { href: '#/profile/' + x.id }, avatar(x, 40)), h('a', { class: 'ellipsis', href: '#/profile/' + x.id }, i === 0 ? 'You' : nameOf(x).split(' ')[0]))])));
        const via = us.slice(1, -1).map(nameOf);
        connection.append(h('div', { class: 'caption' }, p.length === 2 ? h('span', null, h('b', null, 'Direct friends')) : h('span', null, h('b', null, (p.length - 1) + ' degrees of separation'), via.length ? ' via ' + via.join(', ') : '')));
      }
      if (mutual.length) {
        const us = await usersFromIds(mutual.slice(0, 5));
        connection.append(h('div', { class: 'mutuals' }, h('div', { class: 'stackav' }, ...us.map(x => h('a', { href: '#/profile/' + x.id, title: nameOf(x) }, avatar(x, 28)))), h('span', null, `${mutual.length} mutual friend${mutual.length > 1 ? 's' : ''}`)));
      }
    }
  }

  // tabs: Posts / Friends / Followers / Following with a sliding indicator
  const tabs = [['posts', 'Posts', null], ['friends', 'Friends', friends.length], ['followers', 'Followers', followers.length], ['following', 'Following', following.length]];
  const lists = { friends, followers, following };
  const emptyText = { friends: 'No friends yet.', followers: 'No followers yet.', following: 'Not following anyone yet.' };
  let tab = 'posts';
  const body = h('div', { class: 'tab-body' }), ind = h('i', { class: 'ind' });
  const btns = tabs.map(([k, l, n]) => h('button', { class: k === tab ? 'on' : '', onclick: () => select(k) }, l, n != null && h('span', { class: 'count' }, String(n))));
  const seg = h('div', { class: 'seg slide' }, ind, ...btns);
  const moveInd = () => { const on = $('button.on', seg); if (on && on.offsetWidth) { ind.style.width = on.offsetWidth + 'px'; ind.style.transform = `translateX(${on.offsetLeft}px)`; } };
  async function show() {
    const t = tab; body.replaceChildren(spinner()); let el;
    if (t === 'posts') {
      const pager = postsPager('getUserPosts', { authorId: id });
      if (isMe) { const onShared = e => { const box = $('.plist', pager); if (!pager.isConnected) return document.removeEventListener('nx:shared', onShared); if (!box) return; const em = $('.empty', box); em && em.remove(); box.prepend(postCard(e.detail)); }; document.addEventListener('nx:shared', onShared); }
      el = isMe ? h('div', null,
        composerBox(p => { const box = $('.plist', pager); if (!box) return; const e = $('.empty', box); e && e.remove(); box.prepend(postCard(p)); },
          { placeholder: 'Share something with your network...' }), pager) : pager;
    }
    else if (!lists[t].length) el = empty('users', emptyText[t]);
    else { const us = await usersFromIds(lists[t]); if (t !== tab) return; el = h('div', { class: 'card' }, h('div', { class: 'list' }, us.map(x => userRow(x)))); }
    body.replaceChildren(el); body.classList.remove('swap'); void body.offsetWidth; body.classList.add('swap');
  }
  function select(k) { tab = k; btns.forEach((b, i) => b.classList.toggle('on', tabs[i][0] === k)); moveInd(); show(); }
  setTimeout(moveInd, 80); if (window.ResizeObserver) new ResizeObserver(moveInd).observe(seg);
  show();
  return h('div', { class: 'profile' }, bar, cover, head, connection, seg, body);
}

function editProfileDialog(u) {
  const f = { username: h('input', { type: 'text', value: u.username }), displayName: h('input', { type: 'text', value: clean(u.displayName), maxlength: 60 }), bio: h('textarea', null, clean(u.bio)) };
  const field = (l, el) => h('label', { class: 'field' }, h('span', null, l), el);
  let newFile = null, removed = false, shown = u.avatarUrl;
  const avBox = h('div'), picker = h('input', { type: 'file', accept: 'image/*', class: 'hidden' });
  const removeBtn = h('button', { class: 'btn sm', onclick: () => { removed = true; newFile = null; shown = null; drawAv(); } }, 'Remove');
  function drawAv() { avBox.replaceChildren(avatar({ ...u, avatarUrl: shown }, 72)); removeBtn.classList.toggle('hidden', !shown); }
  picker.onchange = () => {
    const file = picker.files[0]; picker.value = ''; if (!file) return;
    if (mediaKind(file) !== 'image') return toast('Choose an image file.', 'err');
    if (file.size > UPLOAD_LIMITS.image) return toast('That photo is too large (10 MB maximum).', 'err');
    newFile = file; removed = false; shown = URL.createObjectURL(file); drawAv();
  };
  drawAv();
  const photo = h('div', { class: 'row avatar-edit' }, avBox, h('div', { class: 'col', style: 'gap:8px' }, h('div', { class: 'row' }, h('button', { class: 'btn sm', onclick: () => picker.click() }, icon('camera'), 'Upload photo'), removeBtn), h('div', { class: 'muted tiny' }, 'JPG or PNG, cropped to a square.')), picker);
  openModal('Edit profile', h('div', { class: 'col' }, photo, field('Username', f.username), field('Display name', f.displayName), field('Bio', f.bio)), close => [
    h('button', { class: 'btn', onclick: close }, 'Cancel'),
    h('button', { class: 'btn primary', onclick: async e => {
      const saveBtn = e.currentTarget; saveBtn.setAttribute('disabled', '');
      let avatarUrl = removed ? '' : (u.avatarUrl || '');
      if (newFile) { const up = await uploadFile(newFile, { avatar: true }); if (!up.ok) { toast(up.error, 'err'); saveBtn.removeAttribute('disabled'); return; } avatarUrl = up.data.url; }
      const nu = await act(api('updateProfile', { user: { id: u.id, username: f.username.value.trim(), email: u.email, displayName: f.displayName.value, avatarUrl, bio: f.bio.value } }), 'Profile updated');
      saveBtn.removeAttribute('disabled');
      if (nu) { state.me = nu; userCache.set(nu.id, Promise.resolve(nu)); close(); buildShell(); route(); }
    } }, 'Save')]);
}

/* ---------------- friends ---------------- */
async function viewFriends() {
  let tab = 'friends'; const body = h('div'); const seg = h('div', { class: 'seg' });
  const tabs = [['friends', 'Friends'], ['requests', 'Requests'], ['suggestions', 'Suggestions'], ['blocked', 'Blocked']];
  async function draw() {
    seg.replaceChildren(...tabs.map(([k, l]) => h('button', { class: tab === k ? 'on' : '', onclick: () => { tab = k; draw(); } }, l)));
    body.replaceChildren(spinner());
    const me = state.me.id;
    if (tab === 'friends') {
      const r = await api('getFriends', { userId: me }); const us = await usersFromIds(r.ok ? r.data : []);
      body.replaceChildren(us.length ? h('div', { class: 'card list' }, ...us.map(u => userRow(u, h('div', { class: 'row' },
        h('button', { class: 'btn sm', onclick: async () => { const c = await act(api('openChat', { otherUserId: u.id })); if (c) location.hash = '#/messages/' + c.id; } }, 'Message'),
        h('button', { class: 'btn sm danger', onclick: async e => { if (await confirmDialog('Remove ' + nameOf(u) + '?', 'Remove') && await act(api('removeFriend', { friendId: u.id }))) e.target.closest('.list-item').remove(); } }, 'Remove'))))) : empty('users', 'No friends yet.'));
    } else if (tab === 'requests') {
      const [pend, sent] = await Promise.all([api('getPendingRequests', { page: 0 }), api('getSentRequests', { page: 0 })]);
      const box = h('div', { class: 'stack' });
      const mk = async (title, reqs, incoming) => {
        const card = h('div', { class: 'card' }, h('div', { class: 'card-title' }, title)); const list = h('div', { class: 'list' });
        for (const rq of reqs) { const u = await getUser(incoming ? rq.fromId : rq.toId);
          list.append(userRow(u, incoming ? h('div', { class: 'row' },
            h('button', { class: 'btn sm primary', onclick: async e => { if (await act(api('acceptFriendRequest', { requestId: rq.id }), 'Friend added')) e.target.closest('.list-item').remove(); } }, 'Accept'),
            h('button', { class: 'btn sm', onclick: async e => { if (await act(api('rejectFriendRequest', { requestId: rq.id }))) e.target.closest('.list-item').remove(); } }, 'Decline'))
            : h('button', { class: 'btn sm', onclick: async e => { if (await act(api('cancelFriendRequest', { requestId: rq.id }))) { state.sentTo.delete(Number(rq.toId)); e.target.closest('.list-item').remove(); } } }, 'Cancel'))); }
        card.append(reqs.length ? list : h('span', { class: 'muted small' }, 'None.')); return card;
      };
      box.append(await mk('Received', pend.ok ? pend.data : [], true), await mk('Sent', sent.ok ? sent.data : [], false)); body.replaceChildren(box);
    } else if (tab === 'suggestions') {
      await loadSent(); const r = await api('getRecommendations'); const rs = r.ok ? r.data : []; const us = await usersFromIds(rs.map(x => x.userId));
      body.replaceChildren(us.length ? h('div', { class: 'card list' }, ...us.map((u, i) => userRow(u, h('div', { class: 'row' }, h('span', { class: 'muted tiny' }, rs[i].mutualCount + ' mutual'),
        addFriendBtn(u, 'btn sm primary'))))) : empty('users', 'No suggestions yet. They appear when your friends have friends.'));
    } else {
      const r = await api('getBlockedUsers'); const us = await usersFromIds(r.ok ? r.data : []);
      body.replaceChildren(us.length ? h('div', { class: 'card list' }, ...us.map(u => userRow(u, h('button', { class: 'btn sm', onclick: async e => { if (await act(api('unblockUser', { targetId: u.id }), 'Unblocked')) e.target.closest('.list-item').remove(); } }, 'Unblock')))) : empty('block', 'You have not blocked anyone.'));
    }
  }
  draw();
  return h('div', null, h('div', { class: 'page-title' }, 'Friends'), seg, body);
}

/* ---------------- saved ---------------- */
async function viewSaved() { return h('div', null, h('div', { class: 'page-title' }, 'Saved'), postsPager('getSavedPosts', {})); }

/* ---------------- notifications ---------------- */
const NOTIF_TEXT = { like: 'liked your post', comment: 'commented on your post', friend_request: 'sent you a friend request', friend_accept: 'accepted your friend request', follow: 'started following you', share: 'shared your post', message: 'sent you a message' };
async function viewNotifications() {
  const wrap = h('div', null, h('div', { class: 'page-title between' }, h('span', null, 'Notifications'),
    h('button', { class: 'btn sm', onclick: async () => { if (await act(api('markAllNotificationsRead'))) { document.querySelectorAll('.notif.unread').forEach(n => n.classList.remove('unread')); refreshBadges(); } } }, icon('check'), 'Mark all read')));
  const list = pagedList(async p => { const r = await api('getNotifications', { unreadOnly: false, page: p }); return r.ok ? r.data : []; }, async n => {
    const u = await getUser(n.actorId); const type = lc(n.type);
    const row = h('div', { class: 'notif' + (n.isRead ? '' : ' unread') }, avatar(u, 42), h('div', { class: 'grow' }, h('div', null, h('b', null, nameOf(u)), ' ' + (NOTIF_TEXT[type] || type)), h('div', { class: 'muted tiny' }, timeAgo(n.createdAt))), !n.isRead && h('span', { class: 'dot' }));
    row.onclick = async () => {
      if (!n.isRead) { await api('markNotificationRead', { notificationId: n.id }); n.isRead = true; row.classList.remove('unread'); refreshBadges(); }
      if (type === 'friend_request') location.hash = '#/friends'; else if (type === 'message') location.hash = '#/messages';
      else if (n.postId) { const r = await api('getPost', { postId: n.postId }); if (r.ok) openModal(null, postCard(r.data), close => [h('button', { class: 'btn', onclick: close }, 'Close')]); else toast(r.error, 'err'); }
      else location.hash = '#/profile/' + n.actorId;
    };
    return row;
  }, empty('bell', 'You are all caught up.'));
  wrap.append(list); return wrap;
}

/* ---------------- messages ---------------- */
async function convTitle(c) {
  if (c.groupId) { const g = await api('getGroup', { groupId: c.groupId }); return { title: g.ok ? g.data.name : 'Group chat', user: null, group: true }; }
  const other = (c.members || []).find(x => x !== state.me.id); const u = await getUser(other); return { title: nameOf(u), user: u, group: false };
}
async function viewMessages(openId) {
  const layout = h('div', { class: 'chat-layout' + (openId ? ' has-chat' : '') });
  const listPanel = h('div', { class: 'panel list-panel' }), chatPanel = h('div', { class: 'panel chat-panel' });
  layout.append(listPanel, chatPanel);
  async function drawList() {
    const r = await api('getConversations', { page: 0 }); const cs = r.ok ? r.data : [];
    const items = await Promise.all(cs.map(async c => ({ c, t: await convTitle(c) })));
    listPanel.replaceChildren(h('div', { class: 'chat-head between' }, h('b', null, 'Chats'), h('button', { class: 'btn sm primary', onclick: newChat }, icon('plus'), 'New')),
      h('div', { style: 'overflow-y:auto;flex:1' }, ...(items.length ? items.map(({ c, t }) => h('a', { class: 'conv' + (c.id === openId ? ' active' : ''), href: '#/messages/' + c.id, style: 'color:var(--text);text-decoration:none' },
        t.user ? avatar(t.user, 44) : h('span', { class: 'avatar', style: 'width:44px;height:44px;background:var(--surface3)' }, icon('group')), h('div', { class: 'grow' }, h('div', { class: 'name ellipsis' }, t.title), h('div', { class: 'muted tiny' }, t.group ? 'Group chat' : 'Direct message')))) : [empty('chat', 'No conversations yet.')])));
  }
  async function newChat() {
    const input = h('input', { type: 'text', placeholder: 'Search username...' }), out = h('div', { class: 'list', style: 'margin-top:12px' });
    let t; input.addEventListener('input', () => { clearTimeout(t); t = setTimeout(async () => { const r = await api('searchUsers', { prefix: input.value.trim() }); out.replaceChildren(...(r.ok ? r.data.filter(u => u.id !== state.me.id).map(u => userRow(u, h('button', { class: 'btn sm primary', onclick: async () => { const c = await act(api('openChat', { otherUserId: u.id })); if (c) { document.querySelector('.overlay').remove(); location.hash = '#/messages/' + c.id; } } }, 'Chat'))) : [])); }, 250); });
    openModal('New message', h('div', null, input, out), close => [h('button', { class: 'btn', onclick: close }, 'Close')]);
  }
  async function drawChat() {
    if (!openId) { chatPanel.replaceChildren(empty('chat', 'Select a conversation.')); return; }
    const cs = await api('getConversations', { page: 0 }); const c = (cs.ok ? cs.data : []).find(x => x.id === openId);
    if (!c) { chatPanel.replaceChildren(empty('x', 'Conversation not found.')); return; }
    const t = await convTitle(c); const body = h('div', { class: 'chat-body' }); let older = 0, loaded = [];
    const input = h('input', { type: 'text', placeholder: 'Message...', maxlength: 5000 });
    const sendBtn = h('button', { class: 'btn primary', onclick: send }, icon('send'));
    async function render() {
      const stick = body.scrollHeight - body.scrollTop - body.clientHeight < 80; body.replaceChildren();
      if (loaded.length >= PAGE * (older + 1)) body.append(h('button', { class: 'btn ghost sm', style: 'align-self:center', onclick: async () => { older++; await fetchPages(); } }, 'Load older'));
      let last = null;
      for (const m of [...loaded].reverse()) { const mine = m.senderId === state.me.id;
        if (c.groupId && !mine && last !== m.senderId) { const u = await getUser(m.senderId); body.append(h('div', { class: 'msg-meta' }, nameOf(u))); }
        last = m.senderId; body.append(h('div', { class: 'msg' + (mine ? ' me' : ''), title: parseDate(m.createdAt).toLocaleString() }, m.content)); }
      if (!loaded.length) body.append(empty('chat', 'Say hello!'));
      if (stick || older === 0) body.scrollTop = body.scrollHeight;
    }
    async function fetchPages() { const all = []; for (let p = 0; p <= older; p++) { const r = await api('getMessages', { conversationId: openId, page: p }); all.push(...(r.ok ? r.data : [])); } loaded = all; await render(); }
    async function send() { const v = input.value.trim(); if (!v) return; input.value = ''; const m = await act(api('sendMessage', { conversationId: openId, content: v })); if (m) { await fetchPages(); drawList(); } else input.value = v; }
    input.addEventListener('keydown', e => { if (e.key === 'Enter') send(); });
    chatPanel.replaceChildren(h('div', { class: 'chat-head' }, h('a', { class: 'icon-btn back-btn', href: '#/messages' }, icon('back')),
      t.user ? h('a', { href: '#/profile/' + t.user.id }, avatar(t.user, 36)) : null, h('b', { class: 'grow ellipsis' }, t.title),
      c.groupId && h('a', { class: 'btn sm', href: '#/groups/' + c.groupId }, 'Group')), body, h('div', { class: 'chat-input' }, input, sendBtn));
    await fetchPages(); api('markConversationRead', { conversationId: openId }).then(refreshBadges);
    every(5000, async () => { const r = await api('getMessages', { conversationId: openId, page: 0 }); if (r.ok && r.data.length && (!loaded.length || r.data[0].id !== loaded[0].id)) { await fetchPages(); drawList(); } });
  }
  drawList(); drawChat();
  return h('div', null, h('div', { class: 'page-title' }, 'Messages'), layout);
}

/* ---------------- groups ---------------- */
async function viewGroups() {
  const r = await api('getMyGroups'); const gs = r.ok ? r.data : [];
  const joinInput = h('input', { type: 'text', placeholder: 'Group ID', style: 'width:110px' });
  const wrap = h('div', null, h('div', { class: 'page-title between' }, h('span', null, 'Groups'), h('button', { class: 'btn primary sm', onclick: createDialog }, icon('plus'), 'New group')),
    h('div', { class: 'card row' }, h('span', { class: 'muted small' }, 'Join with an ID'), joinInput, h('button', { class: 'btn sm', onclick: async () => { const d = await act(api('joinGroup', { groupId: +joinInput.value }), 'Joined group'); if (d !== undefined) route(); else if (d === false) toast('You are already a member'); } }, 'Join')),
    ...(gs.length ? gs.map(g => h('a', { class: 'card row', href: '#/groups/' + g.id, style: 'color:var(--text);text-decoration:none' }, h('span', { class: 'avatar', style: 'width:48px;height:48px;background:var(--accent)' }, icon('group')),
      h('div', { class: 'grow' }, h('div', { class: 'name' }, g.name), h('div', { class: 'muted small ellipsis' }, g.description || 'No description'), h('div', { class: 'muted tiny' }, 'ID ' + g.id)))) : [empty('group', 'You are not in any group yet.')]));
  function createDialog() {
    const name = h('input', { type: 'text', placeholder: 'Group name', maxlength: 100 }), desc = h('textarea', { placeholder: 'Description (optional)' });
    openModal('New group', h('div', { class: 'col' }, name, desc), close => [h('button', { class: 'btn', onclick: close }, 'Cancel'), h('button', { class: 'btn primary', onclick: async () => { const g = await act(api('createGroup', { name: name.value, description: desc.value }), 'Group created'); if (g) { close(); location.hash = '#/groups/' + g.id; } } }, 'Create')]);
  }
  return wrap;
}
async function viewGroup(id) {
  const [gr, mr] = await Promise.all([api('getGroup', { groupId: id }), api('getGroupMembers', { groupId: id })]);
  if (!gr.ok) return empty('x', gr.error);
  const g = gr.data; const members = mr.ok ? mr.data : []; const mine = (members.find(m => lc(m.userId) === lc(state.me.id)) || {}); const role = lc(mine.role);
  const us = await usersFromIds(members.map(m => m.userId));
  const head = h('div', { class: 'card' }, h('div', { class: 'row between' }, h('div', null, h('h2', null, g.name), h('div', { class: 'muted' }, g.description || 'No description'), h('div', { class: 'muted tiny' }, 'Group ID ' + g.id)), h('a', { class: 'icon-btn', href: '#/groups' }, icon('back'))),
    h('div', { class: 'row wrap', style: 'margin-top:12px' },
      role ? h('button', { class: 'btn primary', onclick: async () => { const c = await act(api('openGroupChat', { groupId: id })); if (c) location.hash = '#/messages/' + c.id; } }, icon('chat'), 'Open chat')
           : h('button', { class: 'btn primary', onclick: async () => { if (await act(api('joinGroup', { groupId: id }), 'Joined')) route(); } }, 'Join group'),
      role && role !== 'owner' && h('button', { class: 'btn', onclick: async () => { if (await confirmDialog('Leave this group?', 'Leave') && await act(api('leaveGroup', { groupId: id }))) location.hash = '#/groups'; } }, 'Leave'),
      role === 'owner' && h('button', { class: 'btn danger', onclick: async () => { if (await confirmDialog('This deletes the group, its members and its chat.', 'Delete') && await act(api('deleteGroup', { groupId: id }), 'Group deleted')) location.hash = '#/groups'; } }, icon('trash'), 'Delete group')));
  const list = h('div', { class: 'card list' });
  members.forEach((m, i) => {
    const u = us[i], mr = lc(m.role), isSelf = m.userId === state.me.id, ctl = h('div', { class: 'row' }, h('span', { class: 'tag ' + mr }, mr));
    if (role === 'owner' && !isSelf && mr !== 'owner') {
      ctl.append(h('button', { class: 'btn sm', onclick: async () => { if (await act(api('changeGroupRole', { groupId: id, targetId: u.id, role: mr === 'admin' ? 'member' : 'admin' }), 'Role updated') !== undefined) route(); } }, mr === 'admin' ? 'Demote' : 'Make admin'),
        h('button', { class: 'btn sm', onclick: async () => { if (await confirmDialog('Make ' + nameOf(u) + ' the owner? You become an admin.', 'Transfer', false) && await act(api('transferGroupOwnership', { groupId: id, newOwnerId: u.id }), 'Ownership transferred') !== undefined) route(); } }, 'Make owner'));
    }
    if (role && role !== 'member' && !isSelf && mr !== 'owner' && (role === 'owner' || mr === 'member')) ctl.append(h('button', { class: 'btn sm danger', onclick: async () => { if (await confirmDialog('Remove ' + nameOf(u) + '?', 'Remove') && await act(api('removeGroupMember', { groupId: id, targetId: u.id }))) route(); } }, 'Remove'));
    list.append(userRow(u, ctl));
  });
  return h('div', null, head, h('div', { class: 'section-title' }, `Members (${members.length})`), members.length ? list : empty('users', 'Join the group to see its members.'));
}

/* ---------------- settings ---------------- */
async function viewSettings() {
  const r = await api('getSettings'); const s = r.ok ? r.data : {}; const me = state.me;
  const sw = (label, sub, key) => { const inp = h('input', { type: 'checkbox', checked: !!s[key] }); inp.onchange = () => { s[key] = inp.checked; }; return h('div', { class: 'list-item' }, h('div', { class: 'grow' }, h('div', null, label), sub && h('div', { class: 'muted small' }, sub)), h('label', { class: 'switch' }, inp, h('i'))); };
  const sel = (label, key, opts) => h('div', { class: 'list-item' }, h('div', { class: 'grow' }, label), dropPicker(opts, lc(s[key]), { end: true, aria: label, onChange: v => { s[key] = v; } }));
  const privacy = h('div', { class: 'card' }, h('div', { class: 'card-title' }, 'Privacy & preferences'), h('div', { class: 'list' },
    sw('Private account', 'Only friends can follow you', 'isPrivate'), sel('Default post visibility', 'postVisibility', [['public', 'Public'], ['friends', 'Friends'], ['private', 'Only me']]),
    sel('Who can message me', 'whoCanMessage', [['everyone', 'Everyone'], ['friends', 'Friends'], ['nobody', 'Nobody']]), sw('Notifications', null, 'notifyEnabled'),
    h('div', { class: 'list-item' }, h('div', { class: 'grow' }, 'Language'), dropPicker([['en', 'English'], ['ar', 'العربية']], LANG, { end: true, aria: 'Language', onChange: async v => {
      // The language is kept on this device (works with no server help). Saving it to the account is best-effort and silent:
      // if the database refuses it, the user must not see an error for something that already worked.
      try { const r = await api('updateSettings', { settings: { ...(state.settings || s), language: v, userId: me.id } }); if (r.ok && r.data) state.settings = r.data; } catch (e) { /* ignore */ }
      setLang(v); } }))),
    h('div', { style: 'margin-top:14px' }, h('button', { class: 'btn primary', onclick: async () => { const d = await act(api('updateSettings', { settings: { ...s, userId: me.id } }), 'Settings saved'); if (d) { state.settings = d; applyTheme(); setLang(s.language); } } }, 'Save settings')));
  const oldP = h('input', { type: 'password', placeholder: 'Current password' }), newP = h('input', { type: 'password', placeholder: 'New password (min 8)' });
  const pass = h('div', { class: 'card' }, h('div', { class: 'card-title' }, 'Password'), h('div', { class: 'col' }, oldP, newP,
    h('div', null, h('button', { class: 'btn', onclick: async () => { if (await act(api('changePassword', { oldPassword: oldP.value, newPassword: newP.value }), 'Password changed')) { oldP.value = newP.value = ''; } } }, 'Change password'))));
  const danger = h('div', { class: 'card' }, h('div', { class: 'card-title' }, 'Account'), h('div', { class: 'row wrap' },
    h('button', { class: 'btn', onclick: logout }, icon('logout'), 'Log out'),
    h('button', { class: 'btn danger', onclick: async () => { if (await confirmDialog('Your profile and posts are hidden until you log in again and reactivate.', 'Deactivate') && await act(api('deactivateAccount'), 'Account deactivated')) { state.me = null; showAuth(); } } }, 'Deactivate'),
    h('button', { class: 'btn danger', onclick: deleteDialog }, icon('trash'), 'Delete account')));
  function deleteDialog() { const p = h('input', { type: 'password', placeholder: 'Confirm with your password' });
    openModal('Delete account', h('div', { class: 'col' }, h('p', { class: 'muted', style: 'margin:0' }, 'This permanently removes your posts, comments, messages and connections.'), p), close => [h('button', { class: 'btn', onclick: close }, 'Cancel'),
      h('button', { class: 'btn danger', onclick: async () => { if (await act(api('deleteAccount', { password: p.value }), 'Account deleted')) { close(); state.me = null; showAuth(); } } }, 'Delete forever')]); }
  const cur = document.documentElement.dataset.palette || 'twitter';
  const themeSel = dropPicker([['dark', 'Dark'], ['light', 'Light'], ['system', 'System']], getTheme(), { end: true, aria: 'Theme', onChange: setTheme });
  const themeRow = h('div', { class: 'list-item', style: 'padding-top:0;margin-bottom:12px' }, h('div', { class: 'grow' }, h('div', null, 'Theme'), h('div', { class: 'muted small' }, 'Saved on this device only')), themeSel);
  const pal = h('div', { class: 'card' }, h('div', { class: 'card-title' }, 'Appearance'), themeRow, h('div', { class: 'palettes' }, PALETTES.map(([k, l, a, b]) =>
    h('button', { class: 'palette' + (k === cur ? ' on' : ''), onclick: e => { setPalette(k); [...e.currentTarget.parentNode.children].forEach(x => x.classList.remove('on')); e.currentTarget.classList.add('on'); } },
      h('div', { class: 'sw', style: `background:linear-gradient(135deg,${a},${b})` }), h('b', null, l)))));
  return h('div', { class: 'stack' }, h('div', { class: 'page-title' }, 'Settings'),
    h('div', { class: 'card row' }, avatar(me, 52), h('div', { class: 'grow' }, h('div', { class: 'name' }, nameOf(me)), h('div', { class: 'muted small' }, '@' + me.username + ' · ' + me.email)), h('a', { class: 'btn', href: '#/profile/' + me.id }, 'View profile')), pal, privacy, pass, danger);
}

/* ---------------- moderation ---------------- */
async function viewModeration() {
  let status = 'open'; const body = h('div'), seg = h('div', { class: 'seg' });
  async function draw() {
    seg.replaceChildren(...['open', 'reviewing', 'resolved', 'dismissed'].map(s => h('button', { class: status === s ? 'on' : '', onclick: () => { status = s; draw(); } }, s[0].toUpperCase() + s.slice(1))));
    body.replaceChildren(spinner());
    const r = await api('getReports', { status, page: 0 });
    if (!r.ok) { body.replaceChildren(empty('shield', r.error)); return; }
    if (!r.data.length) { body.replaceChildren(empty('shield', 'No ' + status + ' reports.')); return; }
    const cards = [];
    for (const rp of r.data) {
      const reporter = await getUser(rp.reporterId); const target = rp.postId ? null : await getUser(rp.reportedUserId);
      cards.push(h('div', { class: 'card' }, h('div', { class: 'row between' }, h('span', { class: 'tag' }, lc(rp.reason).replace('_', ' ')), h('span', { class: 'muted tiny' }, timeAgo(rp.createdAt))),
        h('div', { style: 'margin:8px 0' }, 'Reported by ', userName(reporter), rp.postId ? [' · ', h('a', { href: '#', onclick: async e => { e.preventDefault(); const p = await api('getPost', { postId: rp.postId }); if (p.ok) openModal(null, postCard(p.data), c => [h('button', { class: 'btn', onclick: c }, 'Close')]); else toast(p.error, 'err'); } }, 'view post #' + rp.postId)] : [' · user ', userName(target)]),
        rp.details && h('div', { class: 'muted small', style: 'white-space:pre-wrap' }, rp.details),
        h('div', { class: 'row wrap', style: 'margin-top:10px' }, ...['reviewing', 'resolved', 'dismissed'].filter(s => s !== status).map(s => h('button', { class: 'btn sm' + (s === 'resolved' ? ' primary' : ''), onclick: async () => { if (await act(api('resolveReport', { reportId: rp.id, status: s }), 'Report ' + s)) draw(); } }, s[0].toUpperCase() + s.slice(1))))));
    }
    body.replaceChildren(h('div', { class: 'stack' }, ...cards));
  }
  draw();
  return h('div', null, h('div', { class: 'page-title' }, 'Moderation'), seg, body);
}
const postLink = id => `${(typeof getAppOrigin === 'function' ? getAppOrigin() : location.origin)}/#/post/${id}`;

/* ---------------- boot ---------------- */
(async function boot() {
  let uid = +sessionStorage.getItem('uid');
  if (!uid) { try { uid = +localStorage.getItem('nx_uid'); } catch (e) { /* ignore */ } }   // "Keep me logged in" survives closing the browser
  if (uid) {
    // getProfile is public, so also ask for something that needs a real login (settings) to know the server session is alive
    const [alive, r] = await Promise.all([api('getSettings'), api('getProfile', { userId: uid })]);
    if (alive.ok && r.ok) await startSession(r.data);
  }
  if (!state.me) {
    let token = null;
    try { token = localStorage.getItem(TOKEN_KEY); } catch (e) { /* ignore */ }
    if (token) {
      const r = await api('resumeSession', { token });
      if (r.ok && r.data) await startSession(r.data);
      else { try { localStorage.removeItem(TOKEN_KEY); } catch (e) { /* ignore */ } }
    }
  }
  if (!state.me) { location.hash = '#/login'; showAuth(); } else route();
})();
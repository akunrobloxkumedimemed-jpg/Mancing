/* Jembatan Gems: Fish Kita <-> Animekita
 *
 * Animekita membuka game dengan  ?name=...&uid=<id akun>&gems=<saldo gems akun>
 *  - gems di URL  -> dipakai sebagai saldo awal di game (menimpa saldo lokal/lama)
 *  - setiap saldo berubah di game (gacha, beli, jual ikan) -> dikirim ke Animekita:
 *      { type:"fishkita:gems", uid, gems:<saldo baru>, delta:<selisih> }
 *  - Animekita boleh mengirim balik saldo terbaru ke game:
 *      { type:"animekita:gems", gems:<saldo> }   (mis. setelah top up)
 * Pengiriman lewat window.ReactNativeWebView.postMessage (WebView) atau parent.postMessage (iframe).
 * Tanpa parameter gems, game jalan seperti biasa dengan saldo sendiri.
 * Harus dimuat SEBELUM app.js. */
(function () {
  var q;
  try { q = new URLSearchParams(location.search); } catch (e) { return; }
  var uid = q.get("uid");
  if (!uid || !/^[A-Za-z0-9_-]{6,64}$/.test(uid)) return;

  var raw = q.get("gems");
  var start = (raw !== null && raw !== "" && isFinite(Number(raw))) ? Math.max(0, Math.floor(Number(raw))) : null;
  var KEY = "animekita_fishing_db_v1_" + uid;
  var FLAG = "fk-gems-seed-" + uid;
  var last = start;
  var seedAfterCreate = false;

  function toHost(msg) {
    try { if (window.ReactNativeWebView) window.ReactNativeWebView.postMessage(JSON.stringify(msg)); } catch (e) {}
    try { if (parent !== window) parent.postMessage(msg, "*"); } catch (e) {}
  }

  function clampGems(n) { return Math.max(0, Math.floor(Number(n) || 0)); }

  /* 0) Gems hasil top up yang sudah disetujui (diset js/topup.js sebelum reload) */
  try {
    var PEND_KEY = "fk-topup-pending-" + uid;
    var pend = Math.floor(Number(localStorage.getItem(PEND_KEY)) || 0);
    if (pend > 0) {
      var rawP = localStorage.getItem(KEY);
      var dbP = rawP ? JSON.parse(rawP) : null;
      if (dbP && dbP.users && dbP.users[uid]) {
        dbP.users[uid].gems = clampGems(dbP.users[uid].gems) + pend;
        localStorage.setItem(KEY, JSON.stringify(dbP));
        localStorage.removeItem(PEND_KEY);
      }
    }
  } catch (e) {}

  /* 1) Sebelum game membaca save: paksa saldo = saldo Animekita */
  try {
    var raw0 = localStorage.getItem(KEY);
    var db0 = raw0 ? JSON.parse(raw0) : null;
    var u0 = db0 && db0.users && db0.users[uid];
    if (u0) {
      if (start !== null && clampGems(u0.gems) !== start) {
        u0.gems = start;
        localStorage.setItem(KEY, JSON.stringify(db0));
      } else if (start === null) {
        last = clampGems(u0.gems);
      }
    } else if (start !== null) {
      seedAfterCreate = true; /* pemain baru: save dibuat game dulu, lalu diisi saldo */
    }
  } catch (e) {}

  /* 2) Pantau setiap penyimpanan save game */
  function observe(value) {
    var db, u;
    try { db = JSON.parse(value); u = db && db.users && db.users[uid]; } catch (e) { return value; }
    if (!u) return value;
    var g = clampGems(u.gems);

    if (seedAfterCreate) {
      seedAfterCreate = false;
      var tries = Number(sessionStorage.getItem(FLAG) || 0);
      if (start !== null && g !== start && tries < 2) {
        try { sessionStorage.setItem(FLAG, String(tries + 1)); } catch (e) {}
        u.gems = start;
        setTimeout(function () { location.reload(); }, 60);
        return JSON.stringify(db);
      }
    }

    if (last === null) { last = g; return value; }
    if (g !== last) {
      var delta = g - last;
      last = g;
      toHost({ type: "fishkita:gems", uid: uid, gems: g, delta: delta, ts: Date.now() });
    }
    return value;
  }

  try {
    var origSet = Storage.prototype.setItem;
    Storage.prototype.setItem = function (k, v) {
      if (this === window.localStorage && k === KEY) {
        try { v = observe(v); } catch (e) {}
      }
      return origSet.call(this, k, v);
    };
  } catch (e) {}

  /* 3) Saldo baru dari Animekita (mis. habis top up) */
  function onHostMessage(ev) {
    var m = ev && ev.data;
    if (typeof m === "string") { try { m = JSON.parse(m); } catch (e) { return; } }
    if (!m || m.type !== "animekita:gems" || typeof m.gems !== "number") return;
    var g = clampGems(m.gems);
    if (g === last) return;
    try {
      var raw1 = localStorage.getItem(KEY);
      var db1 = raw1 ? JSON.parse(raw1) : null;
      if (!db1 || !db1.users || !db1.users[uid]) return;
      db1.users[uid].gems = g;
      last = g;
      Storage.prototype.setItem.call(localStorage, KEY, JSON.stringify(db1));
      location.reload();
    } catch (e) {}
  }
  window.addEventListener("message", onHostMessage);
  document.addEventListener("message", onHostMessage);

  window.__FK_GEMS = { get: function () { return last; } };
  toHost({ type: "fishkita:ready", uid: uid, gems: last });
})();

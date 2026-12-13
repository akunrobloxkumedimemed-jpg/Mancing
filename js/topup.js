/* Top Up Gems Fish Kita (mandiri, tidak lewat Animekita).
 * Alur: pilih paket -> pilih metode -> bayar -> "Saya sudah bayar" -> admin setujui -> Gems masuk otomatis.
 * Data transaksi di Supabase game (lihat supabase-topup.sql). Pengaturan pembayaran di js/topup-config.js. */
(function () {
  var q; try { q = new URLSearchParams(location.search); } catch (e) { return; }
  var uid = q.get("uid");
  var uidOk = !!uid && /^[A-Za-z0-9_-]{6,64}$/.test(uid);
  var pname = (q.get("name") || "Pemain").slice(0, 24);
  var CFG = window.FK_TOPUP || { methods: {} };
  var API = "https://optcttcqbqawiwtwpupw.supabase.co";
  var KEY = "sb_publishable_HuWfCAhH_mdnzDZIIV-_PA_neng8CDs";
  var PEND = "fk-topup-pending-" + uid;

  function rpc(fn, args) {
    var headers = { "Content-Type": "application/json", apikey: KEY };
    if (/^eyJ/.test(KEY)) headers.Authorization = "Bearer " + KEY;
    return fetch(API + "/rest/v1/rpc/" + fn, { method: "POST", headers: headers, body: JSON.stringify(args || {}) })
      .then(function (r) { if (!r.ok) throw new Error("http " + r.status); return r.json(); });
  }
  function rp(n) { return "Rp" + Number(n || 0).toLocaleString("id-ID"); }
  function num(n) { return Number(n || 0).toLocaleString("id-ID"); }
  function h(tag, cls, text) { var e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; }
  function copy(text, done) {
    function fb() { var t = h("textarea"); t.value = text; t.style.cssText = "position:fixed;opacity:0"; document.body.appendChild(t); t.select(); try { document.execCommand("copy"); } catch (e) {} t.remove(); done(); }
    try { if (navigator.clipboard && navigator.clipboard.writeText) navigator.clipboard.writeText(text).then(done, fb); else fb(); } catch (e) { fb(); }
  }

  /* ---------- klaim Gems yang sudah disetujui ---------- */
  var claiming = false;
  function claim(cb) {
    if (!uidOk || claiming) return;
    claiming = true;
    rpc("ak_topup_claim", { p_uid: uid }).then(function (r) {
      claiming = false;
      var g = Math.floor(Number(r && r.gems) || 0);
      if (g > 0) {
        try { localStorage.setItem(PEND, String(g + (Number(localStorage.getItem(PEND)) || 0))); } catch (e) {}
        toast("✅ Top up disetujui: +" + num(g) + " Gems. Memuat ulang…");
        setTimeout(function () { location.reload(); }, 1200);
      } else if (cb) cb();
    }, function () { claiming = false; if (cb) cb(); });
  }

  /* ---------- tampilan ---------- */
  var css = h("style");
  css.textContent =
    "#fk-tu-btn{position:fixed;left:6px;top:calc(50% + 26px);z-index:9997;border:0;border-radius:14px;padding:6px 10px;font:800 12px system-ui,sans-serif;color:#3a2410;background:linear-gradient(180deg,#ffd45a,#f5a623);box-shadow:0 3px 0 #b9740c;opacity:.92}" +
    "html[data-fk-store-open] #fk-tu-btn{display:none!important}" +
    "#fk-tu{position:fixed;inset:0;z-index:99990;display:none;align-items:center;justify-content:center;background:rgba(2,8,20,.72);padding:calc(env(safe-area-inset-top,0px) + 8px) 10px 8px;box-sizing:border-box;font-family:system-ui,sans-serif;color:#e8f4ff}" +
    "#fk-tu.on{display:flex}" +
    "#fk-tu .box{width:min(560px,100%);max-height:100%;display:flex;flex-direction:column;border-radius:18px;background:#0f2236;border:2px solid #2b5c86;box-shadow:0 12px 40px #000a;overflow:hidden}" +
    "#fk-tu .hd{display:flex;align-items:center;gap:8px;padding:10px 12px;background:linear-gradient(180deg,#1b4f7a,#12395a);font-weight:800;font-size:15px}" +
    "#fk-tu .hd span{flex:1}#fk-tu .hd button{border:0;border-radius:10px;background:#ffffff22;color:#fff;font:800 13px system-ui;padding:6px 10px}" +
    "#fk-tu .bd{padding:12px;overflow:auto;-webkit-overflow-scrolling:touch}" +
    "#fk-tu .grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:8px}" +
    "#fk-tu .card{position:relative;border:2px solid #2b5c86;border-radius:14px;background:#14304b;color:#e8f4ff;padding:10px 8px;text-align:center;font:700 13px system-ui}" +
    "#fk-tu .card:active{transform:translateY(1px);background:#1a3d5e}#fk-tu .card[disabled]{opacity:.45}" +
    "#fk-tu .card b{display:block;font-size:17px;color:#7fe0d2}#fk-tu .card i{display:block;font-style:normal;color:#ffd45a;margin-top:2px}" +
    "#fk-tu .tag{position:absolute;top:-8px;right:8px;background:#a855f7;color:#fff;border-radius:99px;padding:1px 8px;font-size:10px}" +
    "#fk-tu .row{display:flex;gap:8px;align-items:center;margin-top:8px}" +
    "#fk-tu .btn{border:0;border-radius:12px;padding:10px 14px;font:800 14px system-ui;color:#3a2410;background:linear-gradient(180deg,#ffd45a,#f5a623);box-shadow:0 3px 0 #b9740c}" +
    "#fk-tu .btn.g{color:#fff;background:#2b5c86;box-shadow:0 3px 0 #1b3f5e}#fk-tu .btn[disabled]{opacity:.5}" +
    "#fk-tu .note{font-size:12px;color:#9db8d0;margin:8px 0}#fk-tu .err{color:#ff8a8a;font-weight:700;font-size:13px;margin-top:8px}" +
    "#fk-tu .box2{border:2px dashed #2b5c86;border-radius:14px;padding:10px;text-align:center;margin-top:8px}" +
    "#fk-tu .box2 img{max-width:min(240px,60vw);max-height:44vh;border-radius:10px;background:#fff}" +
    "#fk-tu .big{font-size:22px;font-weight:900;color:#ffd45a;letter-spacing:.5px;word-break:break-all}" +
    "#fk-tu .tx{display:flex;justify-content:space-between;gap:8px;padding:8px 0;border-bottom:1px solid #1d4262;font-size:13px}" +
    "#fk-tu .st{font-weight:800;border-radius:99px;padding:1px 9px;font-size:11px;height:fit-content}" +
    "#fk-tu .st.pending{background:#f59e0b;color:#3a2410}#fk-tu .st.approved{background:#22c55e;color:#052e14}#fk-tu .st.rejected{background:#ef4444;color:#fff}" +
    "#fk-tu-t{position:fixed;left:50%;bottom:calc(env(safe-area-inset-bottom,0px) + 16px);transform:translateX(-50%);z-index:99999;background:#0f2236;color:#fff;border:2px solid #38bdf8;border-radius:14px;padding:9px 14px;font:700 13px system-ui;display:none}";
  document.head.appendChild(css);

  var tt = h("div"); tt.id = "fk-tu-t"; document.body.appendChild(tt);
  var tth = 0;
  function toast(m) { tt.textContent = m; tt.style.display = "block"; clearTimeout(tth); tth = setTimeout(function () { tt.style.display = "none"; }, 3200); }

  var btn = h("button", null, "＋ Top Up"); btn.id = "fk-tu-btn"; btn.type = "button";
  var ov = h("div"); ov.id = "fk-tu";
  var box = h("div", "box"), hd = h("div", "hd"), title = h("span", null, "Top Up Gems"), bd = h("div", "bd");
  var back = h("button", null, "‹"), hist = h("button", null, "Riwayat"), close = h("button", null, "✕");
  back.type = hist.type = close.type = "button";
  hd.append(back, title, hist, close); box.append(hd, bd); ov.appendChild(box);
  document.body.append(btn, ov);

  var packs = null, state = { view: "packs", pack: null, method: null }, busy = false;
  function setTitle(t) { title.textContent = t; }
  function show(view) { state.view = view; back.style.display = (view === "packs" || view === "done") ? "none" : ""; render(); }

  function render() {
    bd.textContent = "";
    if (!uidOk) {
      setTitle("Top Up Gems");
      bd.appendChild(h("div", "note", "Top up butuh akun. Buka game ini dari aplikasi Animekita (sudah login) supaya Gems tersimpan di akunmu."));
      return;
    }
    if (state.view === "packs") return viewPacks();
    if (state.view === "method") return viewMethod();
    if (state.view === "pay") return viewPay();
    if (state.view === "done") return viewDone();
    if (state.view === "history") return viewHistory();
  }

  function viewPacks() {
    setTitle("Pilih Paket Gems");
    if (!packs) {
      bd.appendChild(h("div", "note", "Memuat paket…"));
      rpc("ak_topup_packages").then(function (r) { packs = Array.isArray(r) ? r : []; if (state.view === "packs") render(); },
        function () { bd.textContent = ""; bd.appendChild(h("div", "err", "Gagal memuat paket. Cek internet lalu buka lagi.")); });
      return;
    }
    if (!packs.length) { bd.appendChild(h("div", "note", "Paket belum tersedia.")); return; }
    var grid = h("div", "grid");
    packs.forEach(function (p) {
      var c = h("button", "card"); c.type = "button";
      if (p.tag) c.appendChild(h("span", "tag", p.tag));
      c.appendChild(h("div", null, p.name));
      c.appendChild(h("b", null, "💠 " + num(p.gems)));
      c.appendChild(h("i", null, rp(p.price)));
      c.onclick = function () { state.pack = p; show("method"); };
      grid.appendChild(c);
    });
    bd.appendChild(grid);
    bd.appendChild(h("div", "note", "1 Gems = Rp1. Gems masuk otomatis setelah pembayaran diverifikasi admin."));
  }

  function methodOk(m) { return m && (m.qrImage || m.number); }
  function viewMethod() {
    setTitle("Metode Pembayaran · " + rp(state.pack.price));
    ["qris", "shopeepay", "gopay", "dana"].forEach(function (id) {
      var m = (CFG.methods || {})[id] || { name: id };
      var ok = methodOk(m);
      var c = h("button", "card"); c.type = "button"; c.style.cssText = "display:block;width:100%;margin-bottom:8px;text-align:left";
      c.appendChild(h("div", null, m.name || id));
      if (!ok) c.appendChild(h("i", null, "Belum tersedia")), c.disabled = true;
      c.onclick = function () { state.method = id; show("pay"); };
      bd.appendChild(c);
    });
  }

  function viewPay() {
    var m = CFG.methods[state.method] || {};
    setTitle(m.name || "Pembayaran");
    bd.appendChild(h("div", "note", "Bayar tepat sebesar:"));
    var amt = h("div", "box2"); amt.appendChild(h("div", "big", rp(state.pack.price))); amt.appendChild(h("div", "note", "untuk " + num(state.pack.gems) + " Gems (" + state.pack.name + ")"));
    bd.appendChild(amt);
    var pay = h("div", "box2");
    if (m.qrImage) {
      var im = h("img"); im.src = m.qrImage; im.alt = "QRIS"; pay.appendChild(im);
      pay.appendChild(h("div", "note", "Buka e-wallet / m-Banking lalu pindai kode QR ini."));
    }
    if (m.number) {
      pay.appendChild(h("div", "big", m.number));
      var cp = h("button", "btn g", "Salin nomor"); cp.type = "button"; cp.style.marginTop = "6px";
      cp.onclick = function () { copy(m.number, function () { toast("Nomor disalin"); }); };
      pay.appendChild(cp);
    }
    if (m.holder) pay.appendChild(h("div", "note", "a.n. " + m.holder));
    bd.appendChild(pay);
    bd.appendChild(h("div", "note", "Setelah membayar, tekan tombol di bawah lalu kirim bukti bayar ke admin."));
    var done = h("button", "btn", "Saya sudah bayar"); done.type = "button"; done.style.width = "100%";
    var err = h("div", "err");
    done.onclick = function () {
      if (busy) return; busy = true; done.disabled = true; err.textContent = "";
      rpc("ak_topup_create", { p_uid: uid, p_name: pname, p_package: state.pack.id, p_method: state.method }).then(function (r) {
        busy = false;
        if (r && r.ok) { state.tx = r; show("done"); }
        else { done.disabled = false; err.textContent = r && r.error === "too_many_pending" ? "Masih ada 3 transaksi menunggu. Tunggu admin memprosesnya dulu." : "Gagal membuat transaksi, coba lagi."; }
      }, function () { busy = false; done.disabled = false; err.textContent = "Gagal terhubung. Cek internet lalu coba lagi."; });
    };
    bd.append(done, err);
  }

  function viewDone() {
    setTitle("Menunggu Verifikasi");
    var t = state.tx || {};
    var b = h("div", "box2"); b.appendChild(h("div", "note", "ID Transaksi")); b.appendChild(h("div", "big", t.id || "-"));
    b.appendChild(h("div", "note", num(t.gems) + " Gems · " + rp(t.price)));
    bd.appendChild(b);
    bd.appendChild(h("div", "note", "Kirim bukti pembayaran + ID transaksi ke admin" + (CFG.adminWa ? " (WhatsApp " + CFG.adminWa + ")" : "") + ". Gems masuk otomatis setelah disetujui."));
    var msg = "Halo admin, saya sudah top up Fish Kita.\nID: " + (t.id || "") + "\nPaket: " + num(t.gems) + " Gems (" + rp(t.price) + ")\nNama: " + pname;
    var r = h("div", "row");
    var c = h("button", "btn", "Salin pesan konfirmasi"); c.type = "button"; c.onclick = function () { copy(msg, function () { toast("Pesan disalin, tempel di WhatsApp admin"); }); };
    var hs = h("button", "btn g", "Riwayat"); hs.type = "button"; hs.onclick = function () { show("history"); };
    r.append(c, hs); bd.appendChild(r);
  }

  function viewHistory() {
    setTitle("Riwayat Top Up"); back.style.display = "";
    bd.appendChild(h("div", "note", "Memuat…"));
    rpc("ak_topup_list", { p_uid: uid }).then(function (rows) {
      if (state.view !== "history") return;
      bd.textContent = "";
      if (!rows || !rows.length) { bd.appendChild(h("div", "note", "Belum ada transaksi.")); return; }
      rows.forEach(function (x) {
        var line = h("div", "tx"), l = h("div");
        l.appendChild(h("div", null, x.id + " · " + num(x.gems) + " Gems"));
        l.appendChild(h("div", "note", rp(x.price) + " · " + new Date(x.created_at).toLocaleString("id-ID")));
        if (x.note) l.appendChild(h("div", "note", "Catatan: " + x.note));
        var s = h("span", "st " + x.status, x.status === "pending" ? "Menunggu" : x.status === "approved" ? "Disetujui" : "Ditolak");
        line.append(l, s); bd.appendChild(line);
      });
    }, function () { bd.textContent = ""; bd.appendChild(h("div", "err", "Gagal memuat riwayat.")); });
  }

  back.onclick = function () {
    if (state.view === "history") show("packs");
    else if (state.view === "pay") show("method");
    else if (state.view === "method") show("packs");
  };
  hist.onclick = function () { show("history"); };
  close.onclick = function () { ov.classList.remove("on"); };
  ov.onclick = function (e) { if (e.target === ov) ov.classList.remove("on"); };
  btn.onclick = function () { state.view = "packs"; show("packs"); ov.classList.add("on"); claim(); };

  /* ---------- klaim otomatis ---------- */
  if (uidOk) {
    setTimeout(claim, 2500);
    setInterval(function () { if (!document.hidden) claim(); }, 45000);
    document.addEventListener("visibilitychange", function () { if (!document.hidden) claim(); });
  }
})();

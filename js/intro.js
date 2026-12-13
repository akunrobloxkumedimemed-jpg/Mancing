/* Intro sinematik Fish Kita: fajar di laut -> nelayan melempar kail -> ikan melompat -> judul.
   Digambar langsung di canvas (tanpa file video), berbasis waktu sehingga tetap sinkron walau HP sempat patah-patah.
   Ketuk di mana saja / tombol Lewati untuk melompati. Hanya diputar sekali per sesi. */
(function () {
  var el = document.getElementById("intro");
  if (!el) return;
  function kill() { try { el.remove(); } catch (e) { if (el.parentNode) el.parentNode.removeChild(el); } }
  try {
    var low = false, seen = false;
    try { low = localStorage.getItem("komikita-perf") === "low"; seen = sessionStorage.getItem("fk-intro") === "1"; } catch (e) {}
    var calm = window.matchMedia && matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (low || seen || calm) return kill();
    try { sessionStorage.setItem("fk-intro", "1"); } catch (e) {}

    var cv = el.querySelector("canvas"), g = cv.getContext("2d"), sk = document.getElementById("intro-skip");
    var W = 0, H = 0, dpr = 1, hz = 0, u = 1;
    var END = 7.7, done = false, t0 = 0, raf = 0;

    function size() {
      dpr = Math.min(window.devicePixelRatio || 1, 1.75);
      W = window.innerWidth; H = window.innerHeight;
      cv.width = Math.round(W * dpr); cv.height = Math.round(H * dpr);
      cv.style.width = W + "px"; cv.style.height = H + "px";
      hz = H * 0.56; u = Math.min(W, H) / 100;
    }
    size(); addEventListener("resize", size);

    /* ---------- util ---------- */
    function cl(x, a, b) { return x < a ? a : x > b ? b : x; }
    function lp(a, b, p) { return a + (b - a) * p; }
    function sm(x) { x = cl(x, 0, 1); return x * x * (3 - 2 * x); }
    function oc(x) { x = cl(x, 0, 1); return 1 - Math.pow(1 - x, 3); }
    function ob(x) { x = cl(x, 0, 1); var c = 1.9; return 1 + (c + 1) * Math.pow(x - 1, 3) + c * Math.pow(x - 1, 2); }
    function mx(a, b, p) { return "rgb(" + Math.round(lp(a[0], b[0], p)) + "," + Math.round(lp(a[1], b[1], p)) + "," + Math.round(lp(a[2], b[2], p)) + ")"; }
    function rg(a, al) { return "rgba(" + a[0] + "," + a[1] + "," + a[2] + "," + al + ")"; }
    function rnd(seed) { return function () { seed |= 0; seed = seed + 0x6D2B79F5 | 0; var t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }

    var R = rnd(7), stars = [], i;
    for (i = 0; i < 70; i++) stars.push({ x: R(), y: R() * 0.8, r: 0.4 + R() * 1.1, p: R() * 6.28, s: 1 + R() * 2 });
    var drops = [];
    function burst(t, x, y, n, sp, seed) { var r = rnd(seed); for (var k = 0; k < n; k++) { var a = -Math.PI / 2 + (r() - .5) * 1.7; drops.push({ t: t, x: x, y: y, vx: Math.cos(a) * sp * (0.5 + r()), vy: Math.sin(a) * sp * (0.6 + r() * .8), r: .22 + r() * .3 }); } }
    var T_LAND = 4.65, T_BITE1 = 5.12, T_BITE2 = 5.34, T_JUMP = 5.62, T_FALL = 6.5;
    var rip = [[T_LAND, 1], [T_BITE1, .5], [T_BITE2, .6], [T_JUMP, 1], [T_FALL, 1.1]];

    /* palet malam -> fajar */
    var P = {
      top: [[7, 18, 30], [27, 58, 69]], mid: [[13, 43, 52], [79, 111, 101]], hor: [[42, 75, 76], [223, 177, 123]],
      sTop: [[12, 35, 48], [76, 116, 128]], sHor: [[25, 52, 58], [178, 139, 112]], sBot: [[5, 17, 26], [13, 45, 59]],
      cloud: [[34, 65, 76], [205, 164, 125]], land: [[7, 18, 24], [24, 45, 43]]
    };
    function pc(k, p) { return mx(P[k][0], P[k][1], p); }

    /* ---------- bagian adegan ---------- */
    function sky(t, p) {
      var gr = g.createLinearGradient(0, 0, 0, hz);
      gr.addColorStop(0, pc("top", p)); gr.addColorStop(.55, pc("mid", p)); gr.addColorStop(1, pc("hor", p));
      g.fillStyle = gr; g.fillRect(-20, -20, W + 40, hz + 20);
      var sa = 1 - sm(p * 1.25);
      if (sa > 0) for (var k = 0; k < stars.length; k++) {
        var s = stars[k], a = sa * (0.45 + 0.55 * Math.sin(t * s.s + s.p) * .5 + .25);
        g.fillStyle = "rgba(255,255,255," + cl(a, 0, 1) + ")";
        g.beginPath(); g.arc(s.x * W, s.y * hz, s.r, 0, 6.283); g.fill();
      }
      var ma = 1 - sm(p * 1.1);
      if (ma > 0) {
        var mxp = W * .78, myp = H * .14 + p * u * 6;
        var gg = g.createRadialGradient(mxp, myp, 0, mxp, myp, u * 14); gg.addColorStop(0, "rgba(244,239,201," + .28 * ma + ")"); gg.addColorStop(1, "rgba(244,239,201,0)");
        g.fillStyle = gg; g.fillRect(mxp - u * 14, myp - u * 14, u * 28, u * 28);
        g.fillStyle = "rgba(244,239,201," + ma + ")"; g.beginPath(); g.arc(mxp, myp, u * 3.8, 0, 6.283); g.fill();
        g.fillStyle = "rgba(200,196,160," + .5 * ma + ")";
        g.beginPath(); g.arc(mxp - u * 1, myp + u * .8, u * .8, 0, 6.283); g.arc(mxp + u * 1.2, myp - u * 1, u * .5, 0, 6.283); g.fill();
      }
    }
    var SUNX = function () { return W * (W > H ? .62 : .66); };
    function sun(t, p) {
      var ps = sm((t - 1.1) / 4.6), Rr = u * 8.5, cx = SUNX(), cy = hz + Rr * .95 - ps * Rr * 2.15;
      if (ps <= 0) return;
      g.save(); g.beginPath(); g.rect(-20, -20, W + 40, hz + 20); g.clip();
      var gg = g.createRadialGradient(cx, cy, Rr * .5, cx, cy, Rr * 6.5);
      gg.addColorStop(0, "rgba(255,205,140," + .6 * ps + ")"); gg.addColorStop(.35, "rgba(255,150,110," + .22 * ps + ")"); gg.addColorStop(1, "rgba(255,150,110,0)");
      g.fillStyle = gg; g.fillRect(cx - Rr * 7, cy - Rr * 7, Rr * 14, Rr * 14);
      g.fillStyle = "#ffe6ad"; g.beginPath(); g.arc(cx, cy, Rr, 0, 6.283); g.fill();
      g.restore();
    }
    function cloud(x, y, w, h, col, al) {
      g.fillStyle = col; g.globalAlpha = al;
      g.beginPath(); g.ellipse(x, y, w, h, 0, 0, 6.283); g.ellipse(x - w * .55, y + h * .25, w * .6, h * .7, 0, 0, 6.283); g.ellipse(x + w * .6, y + h * .2, w * .55, h * .65, 0, 0, 6.283); g.fill();
      g.globalAlpha = 1;
    }
    function clouds(t, p) {
      var col = pc("cloud", p), ps = sm(p);
      var defs = [[.18, .30, 11, 1.7, .05, .42], [.62, .22, 14, 2, .035, .36], [.88, .38, 10, 1.5, .06, .4], [.38, .44, 9, 1.2, .045, .3]];
      for (var k = 0; k < defs.length; k++) {
        var d = defs[k], x = ((d[0] * W + t * d[4] * W * 1.6) % (W * 1.4)) - W * .2;
        cloud(x, d[1] * hz, d[2] * u, d[3] * u, col, d[5] * (.7 + .3 * ps));
      }
    }
    function palm(x, y, s, col, lean) {
      g.strokeStyle = col; g.fillStyle = col; g.lineCap = "round";
      g.lineWidth = s * .55; g.beginPath(); g.moveTo(x, y); g.quadraticCurveTo(x + lean * s * .4, y - s * 4, x + lean * s * 1.1, y - s * 8); g.stroke();
      var tx = x + lean * s * 1.1, ty = y - s * 8;
      for (var k = 0; k < 6; k++) {
        var a = -Math.PI / 2 + (k - 2.5) * .62 + lean * .1, L = s * (3.6 + (k % 2) * .8);
        g.lineWidth = s * .3; g.beginPath(); g.moveTo(tx, ty);
        g.quadraticCurveTo(tx + Math.cos(a) * L * .6, ty + Math.sin(a) * L * .6 - s * .9, tx + Math.cos(a) * L, ty + Math.sin(a) * L + s * 1.4); g.stroke();
      }
    }
    function land(t, p) {
      var col = pc("land", p), base = hz + 1;
      g.fillStyle = col;
      g.beginPath(); g.moveTo(-10, base); g.lineTo(-10, hz - u * 2);
      g.bezierCurveTo(W * .04, hz - u * 9, W * .12, hz - u * 7.5, W * .19, hz - u * 3.2);
      g.bezierCurveTo(W * .23, hz - u * 1.4, W * .27, hz - u * .4, W * .3, base); g.closePath(); g.fill();
      palm(W * .09, hz - u * 6.6, u * .95, col, 1); palm(W * .145, hz - u * 5.3, u * .75, col, -1);
      /* pulau jauh di kanan */
      g.beginPath(); g.moveTo(W * .84, base); g.bezierCurveTo(W * .9, hz - u * 2.6, W * .96, hz - u * 2.2, W * 1.03, base); g.closePath(); g.globalAlpha = .75; g.fill(); g.globalAlpha = 1;
    }
    function sea(t, p) {
      var gr = g.createLinearGradient(0, hz, 0, H);
      gr.addColorStop(0, pc("sHor", p)); gr.addColorStop(.18, pc("sTop", p)); gr.addColorStop(1, pc("sBot", p));
      g.fillStyle = gr; g.fillRect(-20, hz, W + 40, H - hz + 20);
      var ps = sm((t - 1.1) / 4.6), sx = SUNX(), span = H - hz, k, f, y;
      /* pantulan matahari */
      if (ps > 0) for (k = 0; k < 46; k++) {
        f = k / 46; y = hz + Math.pow(f, 1.35) * span * .78;
        var w = u * 7 * (.35 + f * 2.2) * ps * (.55 + .45 * Math.sin(k * 2.3 + t * 2.4)), cx = sx + Math.sin(k * 1.7 + t * 1.6) * u * (.6 + f * 2);
        g.fillStyle = "rgba(255,222,168," + (.6 * (1 - f * .9) * ps) + ")";
        g.fillRect(cx - w / 2, y, w, 1 + f * 2.4);
      }
      /* garis ombak berjalan */
      g.lineCap = "round";
      for (k = 0; k < 22; k++) {
        f = Math.pow(k / 22, 1.7); y = hz + 3 + f * span;
        g.strokeStyle = "rgba(190,215,255," + (.05 + f * .09) + ")"; g.lineWidth = .6 + f * 1.6;
        var dl = 16 + f * 60; g.setLineDash([dl, dl * (1.2 + (k % 3) * .6)]); g.lineDashOffset = -(t * (6 + f * 40) * (k % 2 ? 1 : -1)) - k * 31;
        g.beginPath(); g.moveTo(-20, y); g.lineTo(W + 20, y); g.stroke();
      }
      g.setLineDash([]);
    }
    function bird(x, y, s, fl) {
      var a = Math.sin(fl) * .9;
      g.beginPath(); g.moveTo(x - s, y - a * s * .5); g.quadraticCurveTo(x - s * .5, y - s * .55 - a * s * .3, x, y);
      g.quadraticCurveTo(x + s * .5, y - s * .55 - a * s * .3, x + s, y - a * s * .5); g.stroke();
    }
    function birds(t, p) {
      if (t < 2.6) return;
      var a = sm((t - 2.6) / 1.2) * (1 - sm((t - 6.4) / 1.0));
      if (a <= 0) return;
      g.strokeStyle = "rgba(18,16,40," + .75 * a + ")"; g.lineWidth = Math.max(1, u * .22); g.lineCap = "round";
      var tt = t - 2.6, bx = W * (1.08 - tt * .075);
      bird(bx, H * .2 + Math.sin(tt) * u, u * 1.5, tt * 9); bird(bx + u * 5, H * .235 + Math.cos(tt * .9) * u, u * 1.1, tt * 8.2 + 1); bird(bx + u * 9.5, H * .19, u * 1.2, tt * 9.6 + 2);
    }

    /* ---------- perahu + nelayan ---------- */
    var BX = function () { return W * (W > H ? .32 : .36); };
    var BY = function () { return hz + (H - hz) * .2; };
    var tilt = 0, bobY = 0;
    function toW(lx, ly) { var c = Math.cos(tilt), s = Math.sin(tilt); return [BX() + u * (lx * c - ly * s), BY() + bobY + u * (lx * s + ly * c)]; }
    function rodAngle(t) {
      var rest = -50 * Math.PI / 180;
      if (t < 3.3) return rest + Math.sin(t * 1.4) * .015;
      if (t < 3.75) return lp(rest, -112 * Math.PI / 180, oc((t - 3.3) / .45));
      if (t < 3.95) return lp(-112 * Math.PI / 180, -26 * Math.PI / 180, sm((t - 3.75) / .2));
      if (t < 4.6) return lp(-26 * Math.PI / 180, -42 * Math.PI / 180, oc((t - 3.95) / .65));
      if (t < T_JUMP) return -42 * Math.PI / 180 + Math.sin(t * 26) * .012 * sm((t - 5) / .3);
      return lp(-42 * Math.PI / 180, -58 * Math.PI / 180, oc((t - T_JUMP) / .5));
    }
    var HAND = [2.6, -6.5], RODL = 19;
    function rodTip(t) { var a = rodAngle(t); return toW(HAND[0] + Math.cos(a) * RODL, HAND[1] + Math.sin(a) * RODL); }
    function boat(t, p) {
      var rim = pc("hor", p), lamp = 1 - sm(p * 1.05);
      /* bayangan di air */
      g.fillStyle = "rgba(4,8,20,.35)"; g.beginPath(); g.ellipse(BX(), BY() + bobY + u * 2.6, u * 17, u * 1.4, 0, 0, 6.283); g.fill();
      g.save(); g.translate(BX(), BY() + bobY); g.rotate(tilt); g.scale(u, u);
      var ink = mx([6, 9, 22], [26, 20, 44], p);
      /* lentera */
      if (lamp > .02) {
        var fl = .85 + .15 * Math.sin(t * 11) * Math.sin(t * 5.3);
        var lg = g.createRadialGradient(-12.4, -5.6, 0, -12.4, -5.6, 12); lg.addColorStop(0, "rgba(255,200,110," + .55 * lamp * fl + ")"); lg.addColorStop(1, "rgba(255,200,110,0)");
        g.fillStyle = lg; g.fillRect(-26, -18, 28, 28);
      }
      g.strokeStyle = ink; g.lineWidth = .35; g.beginPath(); g.moveTo(-12.4, -1.6); g.lineTo(-12.4, -7); g.quadraticCurveTo(-11, -7.6, -10.2, -7); g.stroke();
      g.fillStyle = lamp > .02 ? "rgb(255," + Math.round(196 + 30 * lamp) + ",110)" : "rgb(70,52,60)"; g.fillRect(-13.1, -5.8, 1.5, 1.9);
      g.strokeStyle = ink; g.lineWidth = .22; g.strokeRect(-13.1, -5.8, 1.5, 1.9);
      /* badan nelayan */
      g.fillStyle = ink;
      g.beginPath(); g.moveTo(-5.6, -1.8); g.quadraticCurveTo(-6, -6.5, -4.2, -8.6); g.quadraticCurveTo(-3, -9.4, -1.6, -8.5); g.quadraticCurveTo(-.2, -6, -.4, -1.8); g.closePath(); g.fill();
      g.beginPath(); g.arc(-3, -10.5, 1.75, 0, 6.283); g.fill();
      g.beginPath(); g.ellipse(-3, -11.7, 4, .95, -.04, 0, 6.283); g.fill();
      g.beginPath(); g.moveTo(-5.3, -11.7); g.quadraticCurveTo(-3, -16.2, -.7, -11.7); g.closePath(); g.fill();
      /* lengan + joran */
      var a = rodAngle(t), bend = (t > 5.05 && t < T_FALL + .35) ? sm((t - 5.05) / .4) * (1 - sm((t - T_FALL) / .35)) : 0;
      g.strokeStyle = ink; g.lineCap = "round"; g.lineWidth = 1.25;
      g.beginPath(); g.moveTo(-1.9, -8); g.quadraticCurveTo(.6, -6.2, HAND[0], HAND[1]); g.stroke();
      var ex = HAND[0] + Math.cos(a) * RODL, ey = HAND[1] + Math.sin(a) * RODL;
      var cxp = HAND[0] + Math.cos(a) * RODL * .55 + Math.sin(a) * bend * 2.6, cyp = HAND[1] + Math.sin(a) * RODL * .55 - Math.cos(a) * bend * 2.6;
      g.lineWidth = .5; g.beginPath(); g.moveTo(HAND[0] - Math.cos(a) * 2.2, HAND[1] - Math.sin(a) * 2.2); g.quadraticCurveTo(cxp, cyp, ex + Math.sin(a) * bend * 1.4, ey - Math.cos(a) * bend * 1.4); g.stroke();
      /* lambung */
      g.fillStyle = ink;
      g.beginPath(); g.moveTo(-16, -2.6); g.quadraticCurveTo(-14, 1.6, -8.5, 2.5); g.lineTo(8, 2.5); g.quadraticCurveTo(14, 1.7, 18, -4.2);
      g.quadraticCurveTo(16.6, -2.4, 15, -1.9); g.quadraticCurveTo(0, -.9, -14.6, -1.9); g.closePath(); g.fill();
      /* cahaya tepi dari fajar */
      g.strokeStyle = rg([255, 190, 120], .85 * sm(p * 1.2)); g.lineWidth = .28; g.beginPath(); g.moveTo(15, -1.9); g.quadraticCurveTo(0, -.9, -14.6, -1.9); g.moveTo(18, -4.2); g.quadraticCurveTo(16.6, -2.4, 15, -1.9); g.stroke();
      g.restore();
      /* riak kecil di lambung */
      g.strokeStyle = "rgba(200,220,255,.22)"; g.lineWidth = 1; g.beginPath();
      g.ellipse(BX() - u * 15, BY() + bobY + u * 2.7, u * (3 + Math.sin(t * 2) * .5), u * .5, 0, 0, 6.283); g.ellipse(BX() + u * 15, BY() + bobY + u * 2.7, u * (3.4 + Math.cos(t * 2) * .5), u * .5, 0, 0, 6.283); g.stroke();
    }

    /* ---------- kail, pelampung, ikan ---------- */
    var TX = function () { return W * (W > H ? .64 : .68); };
    var TY = function () { return hz + (H - hz) * .3; };
    function bobberPos(t) {
      var tip0 = rodTip(3.95);
      if (t < 3.95) return null;
      if (t < T_LAND) {
        var f = (t - 3.95) / (T_LAND - 3.95), ex = oc(f * .9 + .1 * f);
        return { x: lp(tip0[0], TX(), f), y: lp(tip0[1], TY(), f) - Math.sin(Math.PI * f) * u * 26, air: true };
      }
      var dip = 0;
      if (t > T_BITE1 && t < T_BITE1 + .22) dip = Math.sin((t - T_BITE1) / .22 * Math.PI) * u * 1.0;
      if (t > T_BITE2 && t < T_JUMP) dip = Math.sin(cl((t - T_BITE2) / (T_JUMP - T_BITE2), 0, 1) * Math.PI * .5) * u * 2.4;
      var bb = Math.sin(t * 3) * u * .22;
      return { x: TX(), y: TY() + bb + dip, air: false, sunk: t >= T_JUMP - .05 };
    }
    var JA = 24;
    function fishPos(t) {
      if (t < T_JUMP || t > T_FALL) return null;
      var f = (t - T_JUMP) / (T_FALL - T_JUMP), x0 = TX(), y0 = TY(), x1 = TX() - u * 12;
      var x = lp(x0, x1, f), y = lp(y0, TY() + u * .8, f) - 4 * JA * u * f * (1 - f);
      var vx = (x1 - x0), vy = (TY() + u * .8 - y0) - 4 * JA * u * (1 - 2 * f);
      return { x: x, y: y, a: Math.atan2(vy, vx) };
    }
    function line(t, p) {
      var tip = rodTip(t), b = bobberPos(t), fp = fishPos(t), tx, ty, taut = 0;
      g.strokeStyle = "rgba(235,240,255,.55)"; g.lineWidth = Math.max(.8, u * .16); g.lineCap = "round";
      if (!b) {
        var sw = Math.sin(t * 2.2) * u * .5;
        g.beginPath(); g.moveTo(tip[0], tip[1]); g.quadraticCurveTo(tip[0] + u * 1.2 + sw, tip[1] + u * 3, tip[0] + u * 1.6 + sw * 1.5, tip[1] + u * 6.2); g.stroke();
        g.fillStyle = "#c8d4e8"; g.beginPath(); g.arc(tip[0] + u * 1.6 + sw * 1.5, tip[1] + u * 6.3, u * .3, 0, 6.283); g.fill();
        return;
      }
      if (fp) { tx = fp.x + Math.cos(fp.a) * u * 3.2; ty = fp.y + Math.sin(fp.a) * u * 3.2; taut = 1; }
      else { tx = b.x; ty = b.y; taut = b.air ? .55 : (t > T_BITE2 ? .9 : .55 + .2 * sm((t - T_LAND) / .8)); }
      var mxp = (tip[0] + tx) / 2, myp = (tip[1] + ty) / 2 + (1 - taut) * u * 9;
      g.beginPath(); g.moveTo(tip[0], tip[1]); g.quadraticCurveTo(mxp, myp, tx, ty); g.stroke();
      if (!fp) {
        var by = b.y; if (b.sunk) { by += u * 2.2 * sm((t - (T_JUMP - .05)) / .08); }
        if (b.sunk && t > T_JUMP + .08) return;
        /* pelampung */
        g.save(); g.translate(b.x, by); g.rotate(b.air ? t * 9 : Math.sin(t * 3) * .1);
        g.fillStyle = "#f4f1e8"; g.beginPath(); g.ellipse(0, 0, u * .95, u * 1.15, 0, 0, 6.283); g.fill();
        g.save(); g.beginPath(); g.ellipse(0, 0, u * .95, u * 1.15, 0, 0, 6.283); g.clip(); g.fillStyle = "#e8433f"; g.fillRect(-u * 1.2, -u * 1.3, u * 2.4, u * 1.25); g.restore();
        g.fillStyle = "rgba(255,255,255,.55)"; g.beginPath(); g.ellipse(-u * .3, -u * .5, u * .22, u * .4, .4, 0, 6.283); g.fill();
        g.restore();
      }
    }
    function fish(t) {
      var fp = fishPos(t); if (!fp) return;
      var s = u * 1.05, wig = Math.sin(t * 34) * .06;
      g.save(); g.translate(fp.x, fp.y); g.rotate(fp.a); g.scale(s, s * (1 + wig));
      var gr = g.createLinearGradient(0, -2.2, 0, 2.2); gr.addColorStop(0, "#ffd06a"); gr.addColorStop(.55, "#ff9a4d"); gr.addColorStop(1, "#ee5f45");
      g.fillStyle = gr; g.beginPath(); g.moveTo(3.7, 0); g.bezierCurveTo(2.2, -2.1, -1.6, -2.2, -3.2, -.5);
      g.lineTo(-5.4, -2.3 + wig * 8); g.lineTo(-4.9, 0); g.lineTo(-5.4, 2.3 - wig * 8); g.lineTo(-3.2, .5); g.bezierCurveTo(-1.6, 2.2, 2.2, 2.1, 3.7, 0); g.closePath(); g.fill();
      g.fillStyle = "#e0553d"; g.beginPath(); g.moveTo(.8, -1.9); g.lineTo(-1.4, -3.5); g.lineTo(-2.3, -1.7); g.closePath(); g.fill();
      g.strokeStyle = "rgba(255,244,210,.7)"; g.lineWidth = .28; g.beginPath(); g.moveTo(2.6, -.6); g.bezierCurveTo(.8, -1.1, -1.2, -1, -2.6, -.2); g.stroke();
      g.fillStyle = "#1a1330"; g.beginPath(); g.arc(2.3, -.55, .34, 0, 6.283); g.fill();
      g.restore();
    }
    function ripples(t) {
      for (var k = 0; k < rip.length; k++) {
        var r0 = rip[k], age = t - r0[0]; if (age < 0 || age > 1.5) continue;
        var cx = k === 4 ? TX() - u * 12 : TX(), cy = k === 4 ? TY() + u * .8 : TY();
        for (var q = 0; q < 3; q++) {
          var a2 = age - q * .16; if (a2 < 0) continue;
          var rx = (.5 + a2 * 9) * u * r0[1], al = (1 - a2 / 1.4) * .5 * (q === 0 ? 1 : .7); if (al <= 0) continue;
          g.strokeStyle = "rgba(220,235,255," + al + ")"; g.lineWidth = Math.max(1, u * .24 * (1 - a2 / 1.6));
          g.beginPath(); g.ellipse(cx, cy, rx, rx * .27, 0, 0, 6.283); g.stroke();
        }
      }
    }
    function sprays(t) {
      var x0 = TX(), y0 = TY(), G = u * 120;
      for (var k = 0; k < drops.length; k++) {
        var d = drops[k], a = t - d.t; if (a < 0 || a > .85) continue;
        var x = d.x + d.vx * a, y = d.y + d.vy * a + G * a * a / 2;
        g.fillStyle = "rgba(235,245,255," + (.85 * (1 - a / .85)) + ")";
        g.beginPath(); g.arc(x, y, d.r * u, 0, 6.283); g.fill();
      }
    }

    /* ---------- judul ---------- */
    function title(t) {
      var ts = 6.1; if (t < ts) return;
      var txt = "Fish Kita", fs = Math.min(W * .15, H * .17, 76), cx = W / 2, cy = H * (W > H ? .3 : .27);
      g.save(); g.font = "900 " + fs + "px ui-monospace,Menlo,Consolas,monospace"; g.textBaseline = "alphabetic"; g.textAlign = "left";
      var cw = g.measureText("M").width - 2, total = cw * txt.length, x = cx - total / 2;
      var fa = sm((t - ts) / .5);
      g.globalAlpha = fa * .85; g.fillStyle = "rgba(6,10,28,.55)";
      var pw = total + fs * .9, ph = fs * 1.45; g.beginPath(); (g.roundRect ? g.roundRect(cx - pw / 2, cy - fs * 1.05, pw, ph, fs * .3) : g.rect(cx - pw / 2, cy - fs * 1.05, pw, ph)); g.fill();
      for (var k = 0; k < txt.length; k++) {
        var ch = txt[k]; if (ch === " ") continue;
        var lt = (t - ts - k * .06) / .5; if (lt <= 0) continue;
        var e = ob(lt), dy = (1 - e) * -fs * .9, al = cl(lt * 2.5, 0, 1), px = x + k * cw, py = cy + dy;
        g.globalAlpha = al;
        g.fillStyle = "#3b1c52"; g.fillText(ch, px + fs * .09, py + fs * .09);
        g.fillStyle = "#8d3f9c"; g.fillText(ch, px + fs * .045, py + fs * .045);
        g.fillStyle = k < 4 ? "#ff9bd6" : "#7ff3d3"; g.fillText(ch, px, py);
      }
      g.globalAlpha = 1; g.restore();
      var sa = sm((t - ts - .75) / .5);
      if (sa > 0) {
        var sf = Math.max(11, Math.min(15, W * .036)), msg = "Mancing santai, bareng teman";
        g.save(); g.font = "700 " + sf + "px system-ui,sans-serif"; g.textAlign = "center";
        var mw = g.measureText(msg).width + sf * 1.8; g.globalAlpha = sa;
        g.fillStyle = "rgba(11,21,48,.72)"; g.beginPath(); (g.roundRect ? g.roundRect(cx - mw / 2, cy + fs * .55, mw, sf * 2.1, sf) : g.rect(cx - mw / 2, cy + fs * .55, mw, sf * 2.1)); g.fill();
        g.fillStyle = "#e7f0fa"; g.fillText(msg, cx, cy + fs * .55 + sf * 1.42); g.restore();
      }
    }

    /* ---------- loop ---------- */
    var burstDone = 0;
    function frame(now) {
      if (done) return;
      if (!t0) t0 = now;
      var t = (now - t0) / 1000, p = sm((t - .5) / 4.2);
      if (!burstDone && t >= T_LAND) { burst(T_LAND, TX(), TY(), 9, u * 26, 11); burstDone = 1; }
      if (burstDone === 1 && t >= T_JUMP) { burst(T_JUMP, TX(), TY(), 20, u * 44, 21); burstDone = 2; }
      if (burstDone === 2 && t >= T_FALL) { burst(T_FALL, TX() - u * 12, TY() + u * .8, 18, u * 36, 31); burstDone = 3; }
      tilt = Math.sin(t * 1.25) * .014; bobY = Math.sin(t * 1.6) * u * .45;
      g.setTransform(dpr, 0, 0, dpr, 0, 0);
      g.save();
      var z = 1.07 - .07 * oc(t / 7); g.translate(W / 2, H * .55); g.scale(z, z); g.translate(-W / 2, -H * .55);
      sky(t, p); sun(t, p); clouds(t, p); land(t, p); sea(t, p); birds(t, p);
      ripples(t); boat(t, p); line(t, p); fish(t); sprays(t);
      g.restore();
      /* vinyet */
      var vg = g.createRadialGradient(W / 2, H * .5, Math.min(W, H) * .35, W / 2, H * .5, Math.max(W, H) * .8);
      vg.addColorStop(0, "rgba(0,0,0,0)"); vg.addColorStop(1, "rgba(3,5,16,.55)"); g.fillStyle = vg; g.fillRect(0, 0, W, H);
      title(t);
      /* fade masuk dari hitam */
      if (t < .7) { g.fillStyle = "rgba(4,6,18," + (1 - t / .7) + ")"; g.fillRect(0, 0, W, H); }
      if (t >= END) return finish();
      raf = requestAnimationFrame(frame);
    }
    function finish() {
      if (done) return; done = true; cancelAnimationFrame(raf);
      el.classList.add("out"); setTimeout(kill, 750);
    }
    sk && sk.addEventListener("click", function (e) { e.stopPropagation(); finish(); });
    el.addEventListener("pointerdown", function () { if (performance.now() - (t0 || performance.now()) > 700) finish(); });
    setTimeout(function () { if (!done) finish(); }, 13000);
    raf = requestAnimationFrame(frame);
  } catch (e) { kill(); }
})();

(function () {
  "use strict";

  var low = false;
  try { low = localStorage.getItem("komikita-perf") === "low"; } catch (_) {}
  if (low) {
    document.documentElement.setAttribute("data-fk-perf", "low");
    document.documentElement.setAttribute("data-perf", "low");
  }

  function el(tag, cls, text) {
    var node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text != null) node.textContent = text;
    return node;
  }

  var toast = el("div", "fk-toast");
  document.body.appendChild(toast);
  var toastTimer = 0;
  function showToast(text) {
    toast.textContent = text;
    toast.classList.add("on");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { toast.classList.remove("on"); }, 2200);
  }

  var mapLaunch = el("button", "fk-map-launch", "🗺️");
  mapLaunch.type = "button";
  mapLaunch.setAttribute("aria-label", "Buka peta lokasi");
  document.body.appendChild(mapLaunch);

  var modal = el("div", "fk-modal");
  modal.setAttribute("role", "dialog");
  modal.setAttribute("aria-modal", "true");
  modal.innerHTML =
    '<div class="fk-map-shell">' +
      '<div class="fk-map-canvas">' +
        '<div class="fk-map-head"><div><h3>Peta Perairan</h3><small>Pratinjau lokasi · belum terhubung</small></div><button type="button" class="fk-close" aria-label="Tutup peta">✕</button></div>' +
        '<div class="fk-island fk-i1"></div><div class="fk-island fk-i2"></div><div class="fk-island fk-i3"></div>' +
        '<button type="button" class="fk-node fk-n1" data-location="Pantai Permata" data-unlocked="1"><span class="fk-node-icon">🏖️</span><span class="fk-node-name">Pantai Permata</span><span class="fk-node-sub">Lokasi konsep</span></button>' +
        '<button type="button" class="fk-node fk-n2" data-location="Kolam Teratai" data-unlocked="1"><span class="fk-node-icon">🌸</span><span class="fk-node-name">Kolam Teratai</span><span class="fk-node-sub">Lokasi konsep</span></button>' +
        '<button type="button" class="fk-node fk-n3 locked" data-location="Gua Biru" data-unlocked="0"><span class="fk-node-icon">🔒</span><span class="fk-node-name">Gua Biru</span><span class="fk-node-sub">Pratinjau terkunci</span></button>' +
        '<button type="button" class="fk-node fk-n4" data-location="Dermaga Tengah" data-unlocked="1"><span class="fk-node-icon">⚓</span><span class="fk-node-name">Dermaga Tengah</span><span class="fk-node-sub">Lokasi konsep</span></button>' +
        '<div class="fk-map-boat" aria-hidden="true">⛵</div>' +
        '<div class="fk-map-weather">Pratinjau · bukan data langsung</div>' +
      '</div>' +
    '</div>';
  document.body.appendChild(modal);

  function closeMap() { modal.classList.remove("on"); }
  mapLaunch.addEventListener("click", function () { modal.classList.add("on"); });
  modal.querySelector(".fk-close").addEventListener("click", closeMap);
  modal.addEventListener("click", function (event) {
    if (event.target === modal) closeMap();
  });
  modal.querySelectorAll(".fk-node").forEach(function (node) {
    node.addEventListener("click", function () {
      if (node.dataset.unlocked !== "1") {
        showToast(node.dataset.location + " masih pratinjau — syarat belum terhubung");
        return;
      }
      showToast("Peta lokasi masih pratinjau — perpindahan belum tersedia");
    });
  });

  function rarityForImage(img) {
    var src = (img.getAttribute("src") || "").toLowerCase();
    var parent = img.parentElement;
    if (!parent || src.indexOf("/fish/") < 0) return;
    var card = parent;
    if (!card.classList.contains("fk-fish-art")) {
      card.classList.add("fk-fish-art");
    }
    var name = src.match(/\/([^\/]+)\.webp(?:$|\?)/);
    var key = name ? name[1] : "";
    var legendary = /(paus|naga|sturgeon|buntal|pausretak|pausfosil|bidadari|todak)/.test(key);
    var epic = /(kakap|kerapu|hiu|arwana|koi|salem|trout|bawalemas)/.test(key);
    var rare = /(cakalang|pelangi|terbang|tuna|salem|layang|cupang)/.test(key);
    card.classList.remove("fk-fish-common", "fk-fish-rare", "fk-fish-epic", "fk-fish-legendary");
    card.classList.add(legendary ? "fk-fish-legendary" : epic ? "fk-fish-epic" : rare ? "fk-fish-rare" : "fk-fish-common");
  }

  function findJoystick() {
    var nodes = document.querySelectorAll("#root div[style]");
    for (var i = 0; i < nodes.length; i++) {
      var node = nodes[i];
      var style = node.style;
      var knob = node.firstElementChild;
      var stage = node.parentElement;
      var width = parseFloat(style.width);
      if (node.getAttribute("data-fk-hud") === "joystick") return node;
      if (stage && stage.style.position === "fixed" && stage.style.zIndex === "70" &&
          style.position === "absolute" && style.touchAction === "none" &&
          style.borderRadius === "50%" && style.width === style.height &&
          width >= 60 &&
          node.children.length === 1 && knob && knob.style.borderRadius === "50%") {
        return node;
      }
    }
    return null;
  }

  function isFishingAction(button, text) {
    return button.getAttribute("data-fk-hud") === "fishing" ||
      text === "Mancing" || text === "Angkat" ||
      text.indexOf("Strike!") >= 0 || text.indexOf("Tarik") >= 0;
  }

  function fishingState(text) {
    if (text.indexOf("Strike!") >= 0) return "bite";
    if (text.indexOf("Tarik") >= 0) return "reel";
    if (text === "Angkat") return "wait";
    if (text === "..." || text.indexOf("Menangkap") >= 0) return "catch";
    return "idle";
  }

  var storeCatalogObserver = null;
  var observedStoreCatalog = null;
  var storeMarkFrame = 0;

  function stopStoreCatalogObserver() {
    if (storeCatalogObserver) storeCatalogObserver.disconnect();
    storeCatalogObserver = null;
    observedStoreCatalog = null;
    if (storeMarkFrame) cancelAnimationFrame(storeMarkFrame);
    storeMarkFrame = 0;
  }

  function scheduleStoreMark() {
    if (storeMarkFrame) return;
    storeMarkFrame = requestAnimationFrame(function () {
      storeMarkFrame = 0;
      var root = document.getElementById("root");
      if (root) markStoreUi(root);
    });
  }

  function watchStoreCatalog(catalog) {
    if (catalog === observedStoreCatalog) return;
    stopStoreCatalogObserver();
    observedStoreCatalog = catalog;
    storeCatalogObserver = new MutationObserver(function () {
      scheduleStoreMark();
    });
    storeCatalogObserver.observe(catalog, { childList: true, subtree: true, attributes: false });
  }

  var rodArtSequence = 0;
  var gachaArtSequence = 0;
  var rodArtPalette = {
    naga: { light: "#fff0a8", mid: "#e5a02d", dark: "#75451f", accent: "#ffe17a" },
    kraken: { light: "#e2d9ff", mid: "#7957d8", dark: "#31295f", accent: "#78f0dc" },
    mustika: { light: "#c5ffe1", mid: "#35b99d", dark: "#145868", accent: "#84f4d0" },
    bintang: { light: "#e6e9ff", mid: "#7777de", dark: "#35355f", accent: "#ffc276" },
    petir: { light: "#fff1a2", mid: "#42c9e8", dark: "#2256a0", accent: "#ffe65f" }
  };

  function rodTypeFromText(text) {
    text = (text || "").toLowerCase();
    if (text.indexOf("rod naga emas") !== -1) return "naga";
    if (text.indexOf("rod kraken") !== -1) return "kraken";
    if (text.indexOf("rod mustika abadi") !== -1) return "mustika";
    if (text.indexOf("rod bintang jatuh") !== -1) return "bintang";
    if (text.indexOf("rod petir") !== -1) return "petir";
    return "";
  }

  function createGachaRodArt(type) {
    var palette = rodArtPalette[type];
    var id = "fkRodShaft" + (++rodArtSequence);
    var ornament = "";
    if (type === "naga") {
      ornament = '<path d="M67 29l4-9 4 7 7-1-4 6 3 6-7-2-6 4 1-7z" fill="' + palette.accent + '" stroke="' + palette.dark + '" stroke-width="1.5"/><circle cx="72" cy="29" r="1.4" fill="' + palette.dark + '"/>';
    } else if (type === "kraken") {
      ornament = '<path d="M37 66c-10-4-13-10-9-15 3-4 9-2 9 2 0 3-3 4-5 2m12 13c9 1 12 6 9 10-2 3-7 1-6-2" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round"/><circle cx="29" cy="49" r="1.5" fill="' + palette.light + '"/>';
    } else if (type === "mustika") {
      ornament = '<path d="M66 23l8 6-3 10h-10l-3-10z" fill="' + palette.accent + '" stroke="' + palette.light + '" stroke-width="1.5"/><path d="M66 23l1 16m7-10-7 2-8-2" fill="none" stroke="' + palette.dark + '" stroke-width="1.2"/>';
    } else if (type === "bintang") {
      ornament = '<path d="M70 18l2.5 6.2 6.5 2.4-6.5 2.5-2.5 6.3-2.5-6.3-6.4-2.5 6.4-2.4z" fill="' + palette.accent + '" stroke="' + palette.light + '" stroke-width="1"/><path d="M59 38l2 1m13-18 1-2" stroke="' + palette.light + '" stroke-width="1.5" stroke-linecap="round"/>';
    } else {
      ornament = '<path d="M68 20l-7 12h7l-4 12 13-16h-7l4-8z" fill="' + palette.accent + '" stroke="' + palette.light + '" stroke-width="1.2" stroke-linejoin="round"/>';
    }

    var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("class", "fk-gacha-rod-art");
    svg.setAttribute("viewBox", "0 0 100 100");
    svg.setAttribute("aria-hidden", "true");
    svg.setAttribute("focusable", "false");
    svg.setAttribute("data-fk-rod-type", type);
    svg.innerHTML =
      '<defs><linearGradient id="' + id + '" x1="0" y1="1" x2="1" y2="0">' +
        '<stop offset="0%" stop-color="' + palette.dark + '"/>' +
        '<stop offset="48%" stop-color="' + palette.mid + '"/>' +
        '<stop offset="100%" stop-color="' + palette.light + '"/>' +
      '</linearGradient></defs>' +
      '<path d="M14 93L28 75" fill="none" stroke="#3b2b26" stroke-width="12" stroke-linecap="round"/>' +
      '<path d="M14 93L28 75" fill="none" stroke="' + palette.dark + '" stroke-width="8" stroke-linecap="round"/>' +
      '<path d="M17 89l4 2m1-7 4 2" stroke="' + palette.light + '" stroke-width="1.5" opacity=".72"/>' +
      '<path d="M37 60l9 2q4 1 2 5l-4 8-10-4z" fill="' + palette.dark + '" stroke="' + palette.light + '" stroke-width="1.5"/>' +
      '<circle cx="41" cy="67" r="3.2" fill="' + palette.accent + '" stroke="' + palette.light + '" stroke-width="1.3"/>' +
      '<path d="M43 69l10 7 5-2" fill="none" stroke="' + palette.light + '" stroke-width="2" stroke-linecap="round"/>' +
      '<path d="M23 81C33 62 43 45 55 31S74 12 86 8" fill="none" stroke="#102435" stroke-width="8" stroke-linecap="round"/>' +
      '<path d="M23 81C33 62 43 45 55 31S74 12 86 8" fill="none" stroke="url(#' + id + ')" stroke-width="5.4" stroke-linecap="round"/>' +
      '<path d="M25 78C36 58 47 41 59 28S76 12 85 10" fill="none" stroke="#fff" stroke-width="1" opacity=".72" stroke-linecap="round"/>' +
      '<g fill="#102435" stroke="' + palette.light + '" stroke-width="1.4"><circle cx="51" cy="36" r="2.4"/><circle cx="66" cy="20" r="2.2"/><circle cx="79" cy="11" r="1.9"/></g>' +
      '<path d="M86 8c5 8 6 16 4 26l-1 9m0 0c6 0 7 6 3 8-3 1-5-2-3-4" fill="none" stroke="#d7f7f1" stroke-width="1.5" stroke-linecap="round"/>' +
      ornament +
      '<circle class="fk-rod-shine" cx="75" cy="17" r="2" fill="#fff"/>';
    return svg;
  }

  var outfitPalettes = [
    { light: "#f6d98d", mid: "#b86b3f", dark: "#50334a", accent: "#73d9c2" },
    { light: "#d8efff", mid: "#488cb5", dark: "#233b62", accent: "#ffc46f" },
    { light: "#ffe2d4", mid: "#cb5f67", dark: "#572f50", accent: "#ffd27a" },
    { light: "#dbf4a8", mid: "#4b9b70", dark: "#234c56", accent: "#ffe68a" },
    { light: "#f2dbff", mid: "#9364c7", dark: "#3d315f", accent: "#75e3dd" },
    { light: "#ffe6ac", mid: "#d28c38", dark: "#594331", accent: "#ff867c" }
  ];

  function makeGachaSvg(className, markup, viewBox) {
    var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("class", className);
    svg.setAttribute("viewBox", viewBox || "0 0 100 100");
    svg.setAttribute("aria-hidden", "true");
    svg.setAttribute("focusable", "false");
    svg.innerHTML = markup;
    return svg;
  }

  function outfitKindFromText(text) {
    text = (text || "").toLowerCase();
    if (/duyung|mermaid/.test(text)) return "mermaid";
    if (/koboi|cowboy/.test(text)) return "cowboy";
    if (/pramuka|scout/.test(text)) return "scout";
    if (/ninja|samurai|ronin|karate|paladin/.test(text)) return "armor";
    if (/ransel|backpack/.test(text)) return "bag";
    if (/celana|jeans|skinny|sarung/.test(text)) return "pants";
    if (/syal|scarf|dasi|ikat leher/.test(text)) return "scarf";
    if (/topi|helm|hat|mahkota/.test(text)) return "hat";
    if (/ponco|jubah|mantel|robe|kelana/.test(text)) return "cape";
    return "coat";
  }

  function createGachaOutfitArt(name) {
    var seed = 0;
    for (var i = 0; i < name.length; i++) seed = (seed * 31 + name.charCodeAt(i)) >>> 0;
    var palette = outfitPalettes[seed % outfitPalettes.length];
    var id = "fkGachaOutfit" + (++gachaArtSequence);
    var kind = outfitKindFromText(name);
    var garment;

    if (kind === "mermaid") {
      garment =
        '<path d="M37 33l13-8 13 8 9 23-10 8-4-10 5 23-13 12-13-12 5-23-4 10-10-8z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M43 32l7 10 7-10m-7 10v17m-11 13q11 8 22 0" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round"/>' +
        '<path d="M43 82l7 7 7-7m-17-2 10 7 10-7" fill="none" stroke="' + palette.light + '" stroke-width="2"/>';
    } else if (kind === "cape") {
      garment =
        '<path d="M40 23l10-7 10 7 15 9-7 13-7-5 8 42-19 9-19-9 8-42-7 5-7-13z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M43 24l7 8 7-8m-7 8v45m-10 2q10 8 20 0" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round"/>' +
        '<circle cx="50" cy="37" r="3" fill="' + palette.light + '"/>';
    } else if (kind === "pants") {
      garment =
        '<path d="M33 18h34l-3 29-3 37-14 3-3-31-3 31-14-3-3-37z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M35 28h30m-15 1v25m-13-8h8m12 0h8" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round"/>' +
        '<circle cx="50" cy="23" r="2.5" fill="' + palette.light + '"/>';
    } else if (kind === "bag") {
      garment =
        '<path d="M35 31q0-12 15-12t15 12l8 7v43q0 7-7 7H34q-7 0-7-7V38z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M40 31q0-8 10-8t10 8m-29 12h38M38 52h24v20H38z" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>' +
        '<path d="M34 40q-9 7-4 20m36-20q9 7 4 20" fill="none" stroke="' + palette.light + '" stroke-width="3"/>';
    } else if (kind === "scarf") {
      garment =
        '<path d="M38 18h24l-4 22 11 38-15 8-7-30-8 30-15-8 12-38z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M40 24h20m-21 7h20m-18 17 10 8 9-8" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round"/>';
    } else if (kind === "hat") {
      garment =
        '<path d="M27 52q3-28 23-30 20 2 23 30l10 8q-31 13-66 0z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M31 49h38m-27-23q8 11 16 0" fill="none" stroke="' + palette.accent + '" stroke-width="4" stroke-linecap="round"/>' +
        '<path d="M50 61v21m-13-7h26" fill="none" stroke="' + palette.light + '" stroke-width="3" stroke-linecap="round"/>';
    } else if (kind === "cowboy") {
      garment =
        '<path d="M23 30q6-8 16-6l11 8 11-8q10-2 16 6l10 17-11 8-7-11v34H31V44l-7 11-11-8z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M24 24q4-13 18-12l8 6 8-6q14-1 18 12l13 3-3 7H14l-3-7z" fill="' + palette.mid + '" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M37 38l13 9 13-9m-13 9v32m-11-9h22" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round"/>';
    } else if (kind === "scout") {
      garment =
        '<path d="M32 29l8-8 10 5 10-5 8 8 12 13-8 10-7-7v35H35V45l-7 7-8-10z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M34 25q2-13 16-13t16 13l8 4-2 7H26l-2-7z" fill="' + palette.mid + '" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M40 39l10 9 10-9m-10 9v26m-11-8h22" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round"/>' +
        '<circle cx="50" cy="56" r="3" fill="' + palette.light + '"/>';
    } else if (kind === "armor") {
      garment =
        '<path d="M34 20l9-8 7 6 7-6 9 8 13 12-8 12-8-6v37H37V38l-8 6-8-12z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M43 18l7 10 7-10m-7 10v36m-12-9 12 8 12-8m-21 17h18" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>' +
        '<path d="M40 34h20" stroke="' + palette.light + '" stroke-width="2"/>';
    } else {
      garment =
        '<path d="M33 24l9-8 8 5 8-5 9 8 13 13-8 12-8-7v39H35V42l-8 7-8-12z" fill="url(#' + id + ')" stroke="' + palette.light + '" stroke-width="3" stroke-linejoin="round"/>' +
        '<path d="M42 20l8 10 8-10m-8 10v45m-9-33 9 7 9-7m-17 19h6m6 0h6" fill="none" stroke="' + palette.accent + '" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>' +
        '<circle cx="50" cy="38" r="2.5" fill="' + palette.light + '"/><circle cx="50" cy="48" r="2" fill="' + palette.light + '"/>';
    }

    return makeGachaSvg("fk-gacha-outfit-art", '<defs><linearGradient id="' + id + '" x1="0" y1="1" x2="1" y2="0"><stop stop-color="' + palette.dark + '"/><stop offset=".52" stop-color="' + palette.mid + '"/><stop offset="1" stop-color="' + palette.light + '"/></linearGradient></defs>' + garment);
  }

  function createGachaIconArt(key) {
    var art = {
      star: '<path d="M50 12l7 23 22 5-18 13 2 24-19-14-20 13 7-23-17-15 23-1z" fill="#f3c762" stroke="#fff0b0" stroke-width="4" stroke-linejoin="round"/><circle cx="50" cy="50" r="35" fill="none" stroke="#ffdc79" stroke-width="3" stroke-dasharray="3 9"/><circle cx="20" cy="22" r="4" fill="#fff1b1"/><circle cx="80" cy="74" r="3" fill="#fff1b1"/>',
      squid: '<path d="M50 14q24 0 23 27-1 17-12 23l5 22-11-15-6 18-7-18-14 13 8-22Q25 54 27 39q1-25 23-25z" fill="#e88bcf" stroke="#ffd8f2" stroke-width="4"/><circle cx="43" cy="39" r="4" fill="#273253"/><circle cx="59" cy="39" r="4" fill="#273253"/><path d="M37 60q13 8 26 0" fill="none" stroke="#8c4c9a" stroke-width="4" stroke-linecap="round"/>',
      glow: '<circle cx="50" cy="47" r="23" fill="#ffd66e" stroke="#fff3b5" stroke-width="5"/><path d="M38 68h24l-5 12H43zM40 84h20" fill="#62d8c0" stroke="#b7ffe8" stroke-width="4" stroke-linecap="round"/><path d="M50 7v12m31 1-9 9M92 48H79M19 29l-9-9M21 48H8" stroke="#ffec9c" stroke-width="5" stroke-linecap="round"/>',
      cricket: '<ellipse cx="50" cy="52" rx="12" ry="25" fill="#83d67d" stroke="#d7ffb0" stroke-width="4"/><circle cx="50" cy="25" r="10" fill="#5bab68" stroke="#d7ffb0" stroke-width="3"/><path d="M45 18Q27 3 19 14m36 4Q73 3 81 14M39 45 21 34m40 11 18-11M39 57 20 66m41-9 19 9M43 73 32 91m25-18 11 18" fill="none" stroke="#a8ec87" stroke-width="4" stroke-linecap="round"/>',
      crystal: '<path d="M50 10 82 32 71 76 50 91 29 76 18 32z" fill="#5ecbe7" stroke="#c6f7ff" stroke-width="5" stroke-linejoin="round"/><path d="M50 10v81M18 32h64M29 76l21-44 21 44M29 76h42" fill="none" stroke="#d9fbff" stroke-width="3" stroke-linejoin="round"/><path d="M50 13 35 33l15-1 15 1z" fill="#a8f2fa"/>',
      worm: '<path d="M18 68q3-24 23-20t19 10q8 11 20 4t3-27" fill="none" stroke="#d98163" stroke-width="19" stroke-linecap="round"/><path d="M18 68q3-24 23-20t19 10q8 11 20 4t3-27" fill="none" stroke="#ffd1a4" stroke-width="3" stroke-dasharray="2 12" stroke-linecap="round"/><circle cx="82" cy="34" r="2.5" fill="#402b44"/>',
      shrimp: '<path d="M73 27q-9-14-27-10-23 5-23 31t24 34q21 8 31-9" fill="#f08c64" stroke="#ffd0a1" stroke-width="5"/><path d="M34 34q17 7 30 1M27 47q17 8 37 2M29 61q14 6 29 3M43 15l-9-10m24 13 9-13" fill="none" stroke="#b75063" stroke-width="4" stroke-linecap="round"/><circle cx="69" cy="29" r="3" fill="#3c354c"/><path d="M68 74l18 11-9-16" fill="#ed745f" stroke="#ffd0a1" stroke-width="3"/>',
      lonceng: '<path d="M24 68h52l-7-10V43q0-17-19-20-19 3-19 20v15z" fill="#e6bb58" stroke="#fff0a8" stroke-width="5" stroke-linejoin="round"/><path d="M18 71h64m-32-48v-8m-9 58q0 11 9 11t9-11" fill="none" stroke="#fff0a8" stroke-width="5" stroke-linecap="round"/><path d="M40 43h20" stroke="#a15f37" stroke-width="4" stroke-linecap="round"/>',
      kurirkado: '<path d="M18 41h64v43H18z" fill="#d95d69" stroke="#ffe0a2" stroke-width="5"/><path d="M45 41h10v43H45zM18 52h64v9H18z" fill="#f3c45f"/><path d="M50 41Q22 34 31 22q10-12 19 19 9-31 19-19 9 12-19 19" fill="#76d4ba" stroke="#d6fff0" stroke-width="4" stroke-linejoin="round"/>',
      matagula: '<path d="M18 50q12-25 32-25t32 25q-12 25-32 25T18 50z" fill="#f3bd62" stroke="#ffe8ac" stroke-width="5"/><circle cx="50" cy="50" r="15" fill="#eefaff" stroke="#81d3da" stroke-width="4"/><circle cx="50" cy="50" r="7" fill="#7150a4"/><circle cx="52" cy="48" r="2.5" fill="#fff"/>',
      rusa: '<path d="M35 35q15-14 30 0l8 12-5 27-18 10-18-10-5-27z" fill="#b97b4e" stroke="#f3d09a" stroke-width="4" stroke-linejoin="round"/><path d="M38 35Q20 21 24 6m14 18Q30 12 32 3m31 32q18-14 14-29M63 24q8-11 6-21" fill="none" stroke="#f4cf86" stroke-width="6" stroke-linecap="round"/><circle cx="42" cy="51" r="3" fill="#24364a"/><circle cx="58" cy="51" r="3" fill="#24364a"/><path d="M46 66q4 4 8 0" fill="none" stroke="#442b3d" stroke-width="3"/>',
      tanduk: '<path d="M24 77Q7 60 17 40q5-10 14-14-2 20 10 26 1-24 14-36 9 20 4 37 14-5 15-26 12 16 7 29-6 20-26 21z" fill="#d6a86a" stroke="#fff0c4" stroke-width="5" stroke-linejoin="round"/><path d="M31 68q18 9 38 0m-33-15 12 4 12-4" fill="none" stroke="#8e5e5b" stroke-width="4" stroke-linecap="round"/>',
      karung: '<path d="M34 18q16 8 32 0l-4 13q13 11 12 34-1 23-24 25-23-2-24-25-1-23 12-34z" fill="#bf9563" stroke="#f3d59b" stroke-width="5" stroke-linejoin="round"/><path d="M36 21q14 8 28 0M29 48q21 9 42 0m-37 18q16 7 32 0" fill="none" stroke="#ffe2aa" stroke-width="4"/><path d="M44 34h12" stroke="#754c56" stroke-width="4" stroke-linecap="round"/>',
      hidung: '<path d="M38 17q12-9 24 0l-3 29q3 10 14 17 5 6-5 11H32q-10-5-5-11 11-7 14-17z" fill="#e99984" stroke="#ffd4b6" stroke-width="5" stroke-linejoin="round"/><ellipse cx="41" cy="68" rx="4" ry="3" fill="#7d4559"/><ellipse cx="59" cy="68" rx="4" ry="3" fill="#7d4559"/>',
      gems: '<path d="M50 9 84 34 72 77 50 91 28 77 16 34z" fill="#70d7cf" stroke="#ddfff0" stroke-width="5" stroke-linejoin="round"/><path d="M16 34h68M28 77l22-43 22 43M50 9v82" fill="none" stroke="#c4fff2" stroke-width="3"/>'
    };
    var markup = art[key] || art.crystal;
    return makeGachaSvg("fk-gacha-icon-art", markup);
  }

  function createGachaBannerArt(view) {
    var holder = el("div", "fk-gacha-banner-art");
    holder.setAttribute("aria-hidden", "true");
    if (view === "Baju Limited") {
      var night = el("span", "fk-gacha-banner-piece fk-gacha-banner-night");
      night.appendChild(createGachaOutfitArt("Setelan Pemburu Malam"));
      var ember = el("span", "fk-gacha-banner-piece fk-gacha-banner-ember");
      ember.appendChild(createGachaOutfitArt("Jubah Kilat Bara"));
      holder.appendChild(night);
      holder.appendChild(ember);
    } else {
      var gift = el("span", "fk-gacha-banner-gift");
      gift.appendChild(createGachaIconArt("kurirkado"));
      holder.appendChild(gift);
    }
    return holder;
  }

  function addGachaOutfitArt(wrapper, catalog, mark) {
    var ancestor = wrapper;
    var name = "";
    while (ancestor && ancestor !== catalog) {
      var text = (ancestor.textContent || "").trim();
      if (text && text.length < 140 &&
          /(baju|kostum|ponco|jubah|syal|ransel|koboi|pramuka|ninja|samurai|ronin|jeans|celana|topi|helm|kemeja|jas|jaket|rompi|mermaid|duyung|13\s+warna)/i.test(text)) {
        name = text;
        break;
      }
      ancestor = ancestor.parentElement;
    }
    if (!name) return;
    mark(wrapper, "data-fk-gacha-custom-art", "outfit");
    if (!wrapper.querySelector(".fk-gacha-outfit-art")) {
      wrapper.appendChild(createGachaOutfitArt(name));
    }
  }

  function addGachaLimitedOutfitArt(catalog, mark) {
    catalog.querySelectorAll('svg[viewBox="0 0 14 16"],svg[viewBox="0 0 16 16"]').forEach(function (source) {
      if (Number(source.getAttribute("width")) < 40) return;
      var ancestor = source.parentElement;
      var item = null;
      var name = "";
      while (ancestor && ancestor !== catalog) {
        var text = ancestor.textContent || "";
        if (text.indexOf("Setelan Pemburu Malam") !== -1) {
          name = "Setelan Pemburu Malam";
          item = ancestor;
          break;
        }
        if (text.indexOf("Jubah Kilat Bara") !== -1) {
          name = "Jubah Kilat Bara";
          item = ancestor;
          break;
        }
        ancestor = ancestor.parentElement;
      }
      if (!name || !item || !source.parentElement) return;
      var wrapper = source.parentElement;
      mark(item, "data-fk-gacha-limited-item", "1");
      mark(source, "data-fk-gacha-original-art", "1");
      mark(wrapper, "data-fk-gacha-custom-art", "outfit");
      if (!wrapper.querySelector(".fk-gacha-outfit-detail")) {
        var art = createGachaOutfitArt(name);
        art.classList.add("fk-gacha-outfit-detail");
        wrapper.appendChild(art);
      }
    });
  }

  function addGachaRodArt(wrapper, catalog, mark) {
    var ancestor = wrapper;
    var type = "";
    while (ancestor && ancestor !== catalog && !type) {
      type = rodTypeFromText(ancestor.textContent);
      ancestor = ancestor.parentElement;
    }
    if (!type) return;
    mark(wrapper, "data-fk-gacha-rod-art", type);
    mark(wrapper, "data-fk-gacha-custom-art", "rod");
    if (!wrapper.querySelector(".fk-gacha-rod-art")) {
      wrapper.appendChild(createGachaRodArt(type));
    }
  }

  function markGachaUi(catalog, view, mark) {
    if (!/^(Baju Limited|Gacha (Natal|Rod|Gaya|Rumah))$/.test(view)) {
      catalog.removeAttribute("data-fk-gacha-view");
      return;
    }

    mark(catalog, "data-fk-gacha-view", view);
    var shell = catalog.firstElementChild;
    var hero = shell && shell.firstElementChild;
    if (hero) mark(hero, "data-fk-gacha-hero", "1");
    if ((view === "Gacha Natal" || view === "Baju Limited") && hero) {
      Array.prototype.forEach.call(hero.children, function (section) {
        if (/Mythic dijamin/i.test(section.textContent || "")) {
          mark(section, "data-fk-gacha-guarantee", "1");
        }
      });
    }
    var hasCanvasArt = !!(hero && hero.querySelector("canvas"));
    var artStage = hasCanvasArt && hero.firstElementChild;
    if (artStage) mark(artStage, "data-fk-gacha-art-stage", "1");

    if (hero) {
      hero.querySelectorAll("*").forEach(function (element) {
        var style = element.style;
        var tag = element.tagName.toLowerCase();
        var text = (element.textContent || "").trim();
        if (hasCanvasArt && style.position === "absolute" &&
            ((tag === "span" && (!text || text === "✦")) ||
             (tag === "div" && !text && !element.children.length))) {
          mark(element, "data-fk-gacha-decor", "1");
        }
        if (tag === "svg") {
          var rect = element.getBoundingClientRect();
          if (rect.width >= 50 || rect.height >= 50) {
            mark(element.parentElement, "data-fk-gacha-vector-art", "1");
          }
        }
      });
    }

    catalog.querySelectorAll('img[src*="/assets/"]').forEach(function (image) {
      var src = (image.getAttribute("src") || "").toLowerCase();
      if (src.indexOf("/assets/banner/natal-bagi-kado.webp") !== -1 ||
          src.indexOf("/assets/banner/baju-secret-hunter.webp") !== -1) {
        var banner = image.parentElement;
        if (!banner) return;
        mark(banner, "data-fk-gacha-banner", "1");
        Array.prototype.forEach.call(banner.children, function (child) {
          var childText = child.textContent || "";
          if (view === "Baju Limited" && child.tagName === "DIV" &&
              /Setelan Pemburu Malam|Jubah Kilat Bara/i.test(childText)) {
            mark(child, "data-fk-gacha-feature-card",
              /Setelan Pemburu Malam/i.test(childText) ? "night" : "ember");
          } else if (child.tagName === "DIV" && child.style.position === "absolute" &&
              child.style.width && child.style.height && child.children.length >= 2) {
            mark(child, "data-fk-gacha-feature-card", "1");
          }
        });
        if (!banner.querySelector(".fk-gacha-banner-art")) {
          banner.insertBefore(createGachaBannerArt(view), image);
        }
        return;
      }

      var parent = image.parentElement;
      if (!parent) return;
      var match = src.match(/\/([^/]+)\.(?:webp|png|jpe?g)(?:[?#]|$)/);
      var key = match ? match[1] : "";
      var glyphs = {
        gems: "◈",
        star: "✦",
        squid: "◉",
        glow: "☼",
        cricket: "✳",
        crystal: "◇",
        worm: "≈",
        shrimp: "⌁",
        lonceng: "◌",
        kurirkado: "✧",
        matagula: "◉",
        rusa: "⌁",
        tanduk: "△",
        karung: "▣",
        hidung: "○"
      };
      var tile = parent.children.length === 1 && !(parent.textContent || "").trim();
      mark(parent, "data-fk-gacha-icon", tile ? "tile" : "inline");
      mark(parent, "data-fk-gacha-glyph", glyphs[key] || "◉");
      mark(parent, "data-fk-gacha-custom-icon", key || "crystal");
      if (!parent.querySelector(".fk-gacha-icon-art")) {
        parent.appendChild(createGachaIconArt(key));
      }
    });

    if (view === "Baju Limited") addGachaLimitedOutfitArt(catalog, mark);

    var canvases = catalog.querySelectorAll("canvas");
    for (var i = 0; i < canvases.length; i++) {
      var canvas = canvases[i];
      if (!canvas.parentElement) continue;
      mark(canvas.parentElement, "data-fk-gacha-canvas",
        hero && hero.contains(canvas) ? "stage" : "item");
      if (view === "Gacha Rod") addGachaRodArt(canvas.parentElement, catalog, mark);
      else if (view === "Gacha Gaya") addGachaOutfitArt(canvas.parentElement, catalog, mark);
    }

    catalog.querySelectorAll("div[style]").forEach(function (element) {
      var color = element.style.backgroundColor || "";
      var rgb = color.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/i);
      if (rgb && Number(rgb[1]) + Number(rgb[2]) + Number(rgb[3]) > 570) {
        mark(element, "data-fk-gacha-surface", "1");
      }
      if (view === "Gacha Gaya" && element.style.display === "grid" &&
          /^repeat\(6/.test(element.style.gridTemplateColumns)) {
        mark(element, "data-fk-gacha-grid", "1");
      }
      if (view === "Gacha Rod" && element.style.display === "grid" &&
          element.children.length === 5 &&
          /repeat\(4,\s*85px\)/.test(element.style.gridTemplateColumns)) {
        mark(element, "data-fk-gacha-stats-grid",
          (element.firstElementChild.textContent || "").trim() === "Rod" ? "head" : "row");
      }
    });
    catalog.querySelectorAll("div[style],span[style]").forEach(function (element) {
      var rgb = (element.style.color || "").match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/i);
      var text = (element.textContent || "").trim();
      var colorValue = rgb ? Number(rgb[1]) + Number(rgb[2]) + Number(rgb[3]) : 0;
      if (rgb && (colorValue < 340 ||
          (colorValue < 500 && (text === "Baju" || /^\d+\s+warna$/.test(text))))) {
        mark(element, "data-fk-gacha-contrast", "1");
      }
      if (view === "Gacha Natal" && element.style.display === "flex" &&
          element.children.length === 3 && element.children[2].style.display === "flex" &&
          element.children[2].style.flexWrap === "wrap" &&
          element.children[2].children.length >= 3) {
        mark(element, "data-fk-gacha-reward-row", "1");
      }
    });
    catalog.querySelectorAll("[data-fk-gacha-grid]").forEach(function (grid) {
      var heading = grid.previousElementSibling;
      var tier = heading && (heading.textContent || "").match(/(Mythic|Legendary|Epic|Rare|Common)/i);
      if (!tier) return;
      Array.prototype.forEach.call(grid.children, function (card) {
        mark(card, "data-fk-gacha-rarity", tier[1].toLowerCase());
      });
    });
  }

  function markStoreUi(root) {
    var storePreviews = {
      "Gacha Rumah": {
        eyebrow: "RUANG & DEKOR",
        intro: "Bangun sudut santai di tepi laut dengan dekor yang kamu kumpulkan.",
        items: [
          ["🏡", "Rumah pemancing", "Pondok kecil untuk pulang setelah melaut"],
          ["🪵", "Dekor dermaga", "Atur suasana di sekitar rumahmu"],
          ["🐠", "Akuarium", "Pamerkan ikan favorit hasil tangkapan"]
        ]
      },
      "Etalase": {
        eyebrow: "KOLEKSI KARAKTER",
        intro: "Atur penampilan dan lihat koleksi pakaianmu dalam satu tempat.",
        items: [
          ["🧥", "Setelan", "Padukan pakaian dari koleksimu"],
          ["🎨", "Pilihan warna", "Temukan kombinasi warna yang pas"],
          ["📸", "Gaya favorit", "Simpan tampilan andalanmu"]
        ]
      },
      "Pet": {
        eyebrow: "TEMAN PERJALANAN",
        intro: "Kenali teman kecil yang bisa menemani petualanganmu di pulau.",
        items: [
          ["🐢", "Teman laut", "Kumpulkan teman dengan karakter unik"],
          ["🦀", "Perawatan", "Rawat dan ajak mereka bertualang"],
          ["🪸", "Koleksi habitat", "Temukan suasana yang cocok untuk mereka"]
        ]
      },
      "Aksesoris": {
        eyebrow: "DETAIL PEMANCING",
        intro: "Tambahkan sentuhan kecil yang bikin penampilanmu terasa personal.",
        items: [
          ["🧢", "Topi & helm", "Lengkapi gaya saat menjelajah"],
          ["🕶️", "Kacamata", "Pilih aksesori dengan warna favoritmu"],
          ["✨", "Efek visual", "Aksen ringan untuk karakter dan perlengkapan"]
        ]
      },
      "Set Aksesoris": {
        eyebrow: "PAKET GAYA",
        intro: "Lihat set bertema yang menyatukan aksesori dan suasana pulau.",
        items: [
          ["🌅", "Nelayan senja", "Warna hangat untuk sore di dermaga"],
          ["🧭", "Penjelajah pulau", "Perlengkapan untuk perjalanan jauh"],
          ["🎏", "Festival laut", "Aksen cerah untuk hari perayaan"]
        ]
      },
      "Pass": {
        eyebrow: "JALUR HADIAH",
        intro: "Rencanakan hadiah dan target yang ingin kamu capai selama bermain.",
        items: [
          ["📅", "Rutinitas harian", "Tantangan kecil untuk sesi mancingmu"],
          ["🪙", "Hadiah bertahap", "Lihat progres dan hadiah berikutnya"],
          ["🏆", "Target musim", "Selesaikan tujuan dengan ritmemu sendiri"]
        ]
      },
      "Tas": {
        eyebrow: "PERLENGKAPAN",
        intro: "Kelola kapasitas dan perlengkapan supaya perjalananmu lebih nyaman.",
        items: [
          ["🎒", "Ransel", "Ruang untuk menyimpan hasil tangkapan"],
          ["🪱", "Slot umpan", "Atur umpan yang siap dipakai"],
          ["🐟", "Koleksi ikan", "Tinjau ikan yang sudah kamu temukan"]
        ]
      }
    };

    function setStoreOpen(open) {
      var html = document.documentElement;
      if (open) {
        if (html.getAttribute("data-fk-store-open") !== "true") {
          html.setAttribute("data-fk-store-open", "true");
        }
      } else {
        html.removeAttribute("data-fk-store-open");
        stopStoreCatalogObserver();
      }
    }

    if (!root) {
      setStoreOpen(false);
      return;
    }
    var buttons = root.querySelectorAll("button");
    var promoTab = null;
    for (var i = 0; i < buttons.length; i++) {
      if ((buttons[i].textContent || "").trim() === "Promo") {
        promoTab = buttons[i];
        break;
      }
    }
    if (!promoTab || !promoTab.parentElement) {
      setStoreOpen(false);
      return;
    }

    var nav = promoTab.parentElement;
    var sidebar = nav.parentElement;
    var content = sidebar && sidebar.parentElement;
    var panel = content && content.parentElement;
    var header = panel && panel.children[0];
    var catalog = content && content.children[1];
    var closeButton = panel && panel.querySelector('button[aria-label="Tutup"]');
    if (!header || !catalog || !closeButton ||
        !panel.getClientRects().length || getComputedStyle(panel).display === "none") {
      setStoreOpen(false);
      return;
    }
    watchStoreCatalog(catalog);
    setStoreOpen(true);

    function mark(element, name, value) {
      if (element && element.getAttribute(name) !== value) element.setAttribute(name, value);
    }

    mark(panel.parentElement, "data-fk-store-overlay", "1");
    mark(panel, "data-fk-store-panel", "1");
    mark(header, "data-fk-store-header", "1");
    mark(content, "data-fk-store-content", "1");
    mark(sidebar, "data-fk-store-sidebar", "1");
    mark(nav, "data-fk-store-nav", "1");
    mark(catalog, "data-fk-store-catalog", "1");

    if (header.children[0]) mark(header.children[0], "data-fk-store-icon", "1");
    if (header.children[1]) mark(header.children[1], "data-fk-store-heading", "1");
    if (header.children[2]) mark(header.children[2], "data-fk-store-currency", "coin");
    if (header.children[3]) mark(header.children[3], "data-fk-store-currency", "gem");
    mark(closeButton, "data-fk-store-close", "1");
    if (sidebar.children[1]) mark(sidebar.children[1], "data-fk-store-scroll", "1");

    var activeTab = "";
    for (var j = 0; j < nav.children.length; j++) {
      var tab = nav.children[j];
      if (tab.tagName !== "BUTTON") continue;
      var selected = (tab.style.background || "").indexOf("linear-gradient") !== -1;
      mark(tab, "data-fk-store-tab", "1");
      mark(tab, "data-fk-store-active", selected ? "true" : "false");
      if (selected) activeTab = (tab.textContent || "").trim();
    }

    if (catalog.getAttribute("data-fk-store-view") !== activeTab) {
      catalog.querySelectorAll(
        "[data-fk-store-card],[data-fk-store-grid],[data-fk-store-frame]," +
        "[data-fk-store-daily-promo],[data-fk-store-daily-grid],[data-fk-store-empty-card],[data-fk-store-empty-icon]," +
        "[data-fk-store-empty-title],[data-fk-store-empty-copy],[data-fk-store-title]," +
        "[data-fk-store-buy],[data-fk-store-details],[data-fk-gacha-hero],[data-fk-gacha-banner]," +
        "[data-fk-gacha-canvas],[data-fk-gacha-icon],[data-fk-gacha-surface]," +
        "[data-fk-gacha-art-stage],[data-fk-gacha-decor],[data-fk-gacha-vector-art]," +
        "[data-fk-gacha-contrast],[data-fk-gacha-grid],[data-fk-gacha-stats-grid],[data-fk-gacha-guarantee]," +
        "[data-fk-gacha-feature-card],[data-fk-gacha-reward-row],[data-fk-gacha-limited-item],[data-fk-gacha-rod-art]," +
        "[data-fk-gacha-custom-icon],[data-fk-gacha-custom-art],[data-fk-gacha-rarity]," +
        "[data-fk-gacha-original-art]"
      ).forEach(function (element) {
        element.removeAttribute("data-fk-store-card");
        element.removeAttribute("data-fk-store-grid");
        element.removeAttribute("data-fk-store-frame");
        element.removeAttribute("data-fk-store-daily-promo");
        element.removeAttribute("data-fk-store-daily-grid");
        element.removeAttribute("data-fk-store-empty-card");
        element.removeAttribute("data-fk-store-empty-icon");
        element.removeAttribute("data-fk-store-empty-title");
        element.removeAttribute("data-fk-store-empty-copy");
        element.removeAttribute("data-fk-store-title");
        element.removeAttribute("data-fk-store-buy");
        element.removeAttribute("data-fk-store-details");
        element.removeAttribute("data-fk-gacha-hero");
        element.removeAttribute("data-fk-gacha-banner");
        element.removeAttribute("data-fk-gacha-canvas");
        element.removeAttribute("data-fk-gacha-icon");
        element.removeAttribute("data-fk-gacha-glyph");
        element.removeAttribute("data-fk-gacha-surface");
        element.removeAttribute("data-fk-gacha-art-stage");
        element.removeAttribute("data-fk-gacha-decor");
        element.removeAttribute("data-fk-gacha-vector-art");
        element.removeAttribute("data-fk-gacha-contrast");
        element.removeAttribute("data-fk-gacha-grid");
        element.removeAttribute("data-fk-gacha-stats-grid");
        element.removeAttribute("data-fk-gacha-guarantee");
        element.removeAttribute("data-fk-gacha-feature-card");
        element.removeAttribute("data-fk-gacha-reward-row");
        element.removeAttribute("data-fk-gacha-limited-item");
        element.removeAttribute("data-fk-gacha-rod-art");
        element.removeAttribute("data-fk-gacha-custom-icon");
        element.removeAttribute("data-fk-gacha-custom-art");
        element.removeAttribute("data-fk-gacha-rarity");
        element.removeAttribute("data-fk-gacha-original-art");
        element.querySelectorAll(
          ".fk-gacha-rod-art,.fk-gacha-outfit-art,.fk-gacha-icon-art,.fk-gacha-banner-art"
        ).forEach(function (art) {
          art.remove();
        });
      });
      mark(catalog, "data-fk-store-view", activeTab);
    }
    markGachaUi(catalog, activeTab, mark);

    var empty = /segera hadir|di sini setelah/i.test(catalog.textContent || "");
    mark(catalog, "data-fk-store-empty", empty ? "true" : "false");
    if (empty && catalog.firstElementChild) {
      var emptyCard = catalog.firstElementChild;
      mark(emptyCard, "data-fk-store-empty-card", "1");
      if (emptyCard.children[0]) mark(emptyCard.children[0], "data-fk-store-empty-icon", "1");
      if (emptyCard.children[1]) mark(emptyCard.children[1], "data-fk-store-empty-title", "1");
      if (emptyCard.children[2]) mark(emptyCard.children[2], "data-fk-store-empty-copy", "1");
      var previewData = storePreviews[activeTab];
      var preview = emptyCard.querySelector(".fk-store-preview");
      if (preview && preview.getAttribute("data-view") !== activeTab) {
        preview.remove();
        preview = null;
      }
      if (previewData && !preview) {
        preview = document.createElement("section");
        preview.className = "fk-store-preview";
        preview.setAttribute("data-view", activeTab);
        preview.setAttribute("aria-label", "Pratinjau kategori " + activeTab);

        var previewHead = document.createElement("div");
        previewHead.className = "fk-store-preview-head";
        var eyebrow = document.createElement("span");
        eyebrow.className = "fk-store-preview-eyebrow";
        eyebrow.textContent = previewData.eyebrow;
        var note = document.createElement("span");
        note.className = "fk-store-preview-note";
        note.textContent = "KONSEP · SEGERA HADIR";
        previewHead.append(eyebrow, note);

        var intro = document.createElement("p");
        intro.className = "fk-store-preview-intro";
        intro.textContent = previewData.intro;
        var items = document.createElement("div");
        items.className = "fk-store-preview-items";
        previewData.items.forEach(function (item) {
          var card = document.createElement("article");
          card.className = "fk-store-preview-item";
          var icon = document.createElement("span");
          icon.className = "fk-store-preview-item-icon";
          icon.setAttribute("aria-hidden", "true");
          icon.textContent = item[0];
          var title = document.createElement("b");
          title.textContent = item[1];
          var description = document.createElement("span");
          description.className = "fk-store-preview-item-copy";
          description.textContent = item[2];
          var status = document.createElement("span");
          status.className = "fk-store-preview-item-status";
          status.textContent = "Segera hadir";
          card.append(icon, title, description, status);
          items.appendChild(card);
        });
        var foot = document.createElement("div");
        foot.className = "fk-store-preview-foot";
        foot.textContent = "Pratinjau konsep — belum tersedia untuk dibeli.";
        preview.append(previewHead, intro, items, foot);
        emptyCard.appendChild(preview);
      }
    }

    catalog.querySelectorAll("div[style]").forEach(function (element) {
      var style = element.style;
      if (style.display === "grid" && style.gridTemplateColumns.indexOf("repeat(") === 0) {
        mark(element, "data-fk-store-grid", "1");
        var dailyPromo = false;
        Array.prototype.forEach.call(element.children, function (card) {
          mark(card, "data-fk-store-card", "1");
          if (card.children.length === 4 &&
              (card.children[0].textContent || "").trim() === "Umpan Gratis") {
            mark(card, "data-fk-store-daily-promo", "1");
            dailyPromo = true;
          }
        });
        if (dailyPromo) mark(element, "data-fk-store-daily-grid", "1");
        else element.removeAttribute("data-fk-store-daily-grid");
      }
      if (style.borderRadius && style.border && style.overflow === "hidden" &&
          (style.borderColor === "rgb(234, 223, 199)" || style.borderColor === "rgb(230, 212, 176)")) {
        mark(element, "data-fk-store-frame", "1");
      }
    });

    catalog.querySelectorAll("div").forEach(function (element) {
      if (element.children.length !== 0) return;
      var text = (element.textContent || "").trim();
      if (/^(Paket terbatas|(?:Baju|Selain baju) limited|Peluang\s|Isi peti\s)/i.test(text)) {
        mark(element, "data-fk-store-title", "1");
      }
    });
    catalog.querySelectorAll("button").forEach(function (button) {
      var text = (button.textContent || "").trim();
      if (/^Buka(?:\s|$)/.test(text)) mark(button, "data-fk-store-buy", "1");
      else if (/^Lihat peluang/.test(text)) mark(button, "data-fk-store-details", "1");
    });
  }

  function markEventUi(root) {
    if (!root) return;
    root.querySelectorAll("div[style]").forEach(function (element) {
      if (element.children.length) {
        if (element.hasAttribute("data-fk-event-banner")) {
          element.removeAttribute("data-fk-event-banner");
        }
        return;
      }
      var text = (element.textContent || "").trim();
      var isEvent = element.style.position === "absolute" &&
        element.style.left === "50%" && /·\s*mutasi\b/i.test(text);
      if (isEvent) {
        if (element.getAttribute("data-fk-event-banner") !== "1") {
          element.setAttribute("data-fk-event-banner", "1");
        }
      } else if (element.hasAttribute("data-fk-event-banner")) {
        element.removeAttribute("data-fk-event-banner");
      }
    });
  }

  function enrich() {
    var imgs = document.querySelectorAll("img[src]");
    imgs.forEach(rarityForImage);

    document.querySelectorAll("button,[role=button]").forEach(function (button) {
      var label = (button.getAttribute("aria-label") || "").trim();
      var text = (button.textContent || "").trim();
      var fishingAction = isFishingAction(button, text);
      if (fishingAction && !button.hasAttribute("data-fk-action")) {
        button.setAttribute("data-fk-action", "1");
        button.classList.add("fk-action");
      }
      if (fishingAction) button.setAttribute("data-fk-fishing-state", fishingState(text));
      if (label === "Buka profil") button.setAttribute("data-fk-hud", "player");
      else if (label === "Chat" || label === "Mikrofon" || label === "Suara" || label === "Emoji") {
        button.setAttribute("data-fk-hud", "social");
      } else if (label === "Pulau" || text === "Global" || label === "Global" ||
          text === "Menu" || label === "Menu" || label === "Slot umpan") {
        button.setAttribute("data-fk-hud", label === "Pulau" || label === "Global" || text === "Global" ? "island" : "shortcuts");
      }
      else if (label === "Pengaturan") button.setAttribute("data-fk-hud", "settings");
      else if (fishingAction) {
        button.setAttribute("data-fk-hud", "fishing");
      } else if (/^(Joran|Umpan|Ransel|Buff|Toko)$/.test(text) ||
          /^(Joran|Umpan|Ransel|Buff|Toko)$/.test(label)) {
        button.setAttribute("data-fk-hud", "shortcuts");
      }
    });

    document.querySelectorAll("#root button").forEach(function (button) {
      if (button.textContent.trim() === "Global" && button.parentElement) {
        button.parentElement.setAttribute("data-fk-hud-group", "island-tabs");
      }
    });
    var topProfile = document.querySelector('#root [aria-label="Buka profil"]');
    if (topProfile && topProfile.parentElement) {
      topProfile.parentElement.setAttribute("data-fk-hud-group", "player-row");
      if (topProfile.parentElement.parentElement) {
        topProfile.parentElement.parentElement.setAttribute("data-fk-hud-group", "player-header");
      }
    }
    var joystick = findJoystick();
    if (joystick) {
      joystick.setAttribute("data-fk-hud", "joystick");
      joystick.setAttribute("data-fk-hud-name", "Analog");
    }

    var replacements = {
      "Belum ada teman online": "Belum ada pemancing lain — ajak teman lewat kode pulau.",
      "Belum ada pemain lain di pulau ini": "Pulaumu sepi — tawarkan lokasi ini kepada teman.",
      "Belum ada pemain di peringkat.": "Peringkat sedang menunggu pemancing pertama.",
      "Tasmu kosong. Pergi mancing dulu, yuk!": "Tas masih kosong — lempar kail dan dapatkan ikan pertamamu.",
      "Tidak ada ikan di tab ini.": "Belum ada ikan untuk kategori ini."
    };
    var replRoot = document.getElementById("root");
    var replText = replRoot ? (replRoot.textContent || "") : "";
    var replNeeded = false;
    for (var replKey in replacements) {
      if (replText.indexOf(replKey) !== -1) { replNeeded = true; break; }
    }
    if (replNeeded) replRoot.querySelectorAll("*").forEach(function (node) {
      if (node.children.length === 0 && node.childNodes.length === 1 && node.firstChild.nodeType === 3) {
        var text = (node.textContent || "").trim();
        if (replacements[text]) node.firstChild.nodeValue = replacements[text];
      }
    });

    var root = document.getElementById("root");
    if (root) {
      root.querySelectorAll('img[src*="/assets/shop/gems.webp"]').forEach(function (image) {
        var chip = image.parentElement;
        if (chip && chip.style.display === "flex" && chip.style.height === "48px") {
          chip.setAttribute("data-fk-hud-group", "currency");
        }
      });
      var islandMarked = root.querySelector('[data-fk-hud="island-info"]');
      if (!islandMarked) root.querySelectorAll("*").forEach(function (node) {
        if (node.children.length !== 0 || !/^Pulau\s/.test((node.textContent || "").trim())) return;
        var parent = node.parentElement;
        while (parent && parent !== root) {
          if (/WIB/.test(parent.textContent || "") && parent.getBoundingClientRect().height <= 72) {
            (parent.parentElement || parent).setAttribute("data-fk-hud", "island-info");
            break;
          }
          parent = parent.parentElement;
        }
      });
    }
    markStoreUi(root);
    markEventUi(root);
  }

  var fkDownAt = 0;
  var fkIsDown = false;
  function fkBusy() { return fkIsDown && Date.now() - fkDownAt < 15000; }
  addEventListener("pointerdown", function () { fkIsDown = true; fkDownAt = Date.now(); }, { passive: true, capture: true });
  ["pointerup", "pointercancel", "blur"].forEach(function (name) {
    addEventListener(name, function () { fkIsDown = false; }, { passive: true, capture: true });
  });

  var enrichTimer = 0;
  var observer = new MutationObserver(function () {
    var root = document.getElementById("root");
    var html = document.documentElement;
    if (root) {
      var hasClose = !!root.querySelector('button[aria-label="Tutup"]');
      var isStoreOpen = html.hasAttribute("data-fk-store-open");
      if (isStoreOpen && !hasClose) {
        scheduleStoreMark();
      } else if (!isStoreOpen && hasClose) {
        var hasPromo = false;
        var buttons = root.querySelectorAll("button");
        for (var i = 0; i < buttons.length; i++) {
          if ((buttons[i].textContent || "").trim() === "Promo") {
            hasPromo = true;
            break;
          }
        }
        if (hasPromo) scheduleStoreMark();
      }
    }
    if (enrichTimer) return;
    var runEnrich = function () {
      /* Jangan scan DOM saat jari menahan layar (jalan/analog/tarik joran): ini penyebab HP nge-freeze */
      if (fkBusy()) { enrichTimer = setTimeout(runEnrich, 500); return; }
      enrichTimer = 0;
      enrich();
      applyHudSettings();
    };
    enrichTimer = setTimeout(runEnrich, 800);
  });
  observer.observe(document.body, { childList: true, subtree: true, attributes: false });
  enrich();

  var lastCatchText = "";
  var catchTick = 0;
  var catchRe = /(?:Dapat|Kamu dapat|Berhasil menangkap|Selesai)[^.!]{3,80}/i;
  setInterval(function () {
    if (document.hidden || fkBusy() || document.documentElement.hasAttribute("data-fk-store-open")) return;
    catchTick++;
    var text = "";
    /* murah: cukup baca elemen status/toast game */
    var statuses = document.querySelectorAll("#root [role=status]");
    for (var i = 0; i < statuses.length; i++) text += " " + (statuses[i].textContent || "");
    /* cadangan: baca seluruh teks layar, tapi jarang (innerText memaksa layout) */
    if (!text.trim() && catchTick % 4 === 0) text = document.body.innerText || "";
    var match = text.replace(/\s+/g, " ").match(catchRe);
    if (match && match[0] !== lastCatchText) {
      lastCatchText = match[0];
      showToast(match[0]);
    }
  }, 1500);

  document.addEventListener("pointerdown", function (event) {
    var button = event.target.closest && event.target.closest("button");
    if (button && typeof button.animate === "function") {
      button.animate(
        [{ transform: "scale(1)" }, { transform: "scale(.96)" }, { transform: "scale(1)" }],
        { duration: 180, easing: "ease-out" }
      );
    }
  }, { passive: true });

  var SETTINGS_KEY = "fish-kita-settings-v1";
  var state = {
    tab: "game",
    hudScale: 1,
    hudVisible: { player: true, social: true, island: true, shortcuts: true, fishing: true, joystick: true, settings: true, map: true },
    hudPositions: {},
    hudSizes: {},
    selectedHudId: null,
    layoutMode: false,
    graphics: "auto",
    vibration: true
  };
  try {
    var saved = JSON.parse(localStorage.getItem(SETTINGS_KEY) || "{}");
    if (saved && typeof saved === "object") {
      if (Number.isFinite(saved.hudScale)) state.hudScale = Math.max(.75, Math.min(1.25, saved.hudScale));
      if (saved.hudVisible && typeof saved.hudVisible === "object") {
        Object.keys(state.hudVisible).forEach(function (key) {
          if (typeof saved.hudVisible[key] === "boolean") state.hudVisible[key] = saved.hudVisible[key];
        });
      }
      if (saved.hudPositions && typeof saved.hudPositions === "object") {
        Object.keys(saved.hudPositions).forEach(function (id) {
          var pos = saved.hudPositions[id];
          if (pos && Number.isFinite(pos.x) && Number.isFinite(pos.y)) {
            state.hudPositions[id] = {
              x: Math.max(-window.innerWidth, Math.min(window.innerWidth, pos.x)),
              y: Math.max(-window.innerHeight, Math.min(window.innerHeight, pos.y))
            };
          }
        });
      }
      if (saved.hudSizes && typeof saved.hudSizes === "object") {
        Object.keys(saved.hudSizes).forEach(function (id) {
          var size = saved.hudSizes[id];
          if (Number.isFinite(size)) state.hudSizes[id] = Math.max(.5, Math.min(2, size));
        });
      }
    }
    var storedGraphics = localStorage.getItem("komikita-perf");
    state.graphics = storedGraphics === "low" || storedGraphics === "high" ? storedGraphics : "auto";
    state.vibration = localStorage.getItem("mancing-vib") !== "0";
  } catch (_) {}

  function persistSettings() {
    try {
      localStorage.setItem(SETTINGS_KEY, JSON.stringify({
        hudScale: state.hudScale,
        hudVisible: state.hudVisible,
        hudPositions: state.hudPositions,
        hudSizes: state.hudSizes
      }));
      localStorage.setItem("mancing-vib", state.vibration ? "1" : "0");
    } catch (_) {
      showToast("Pengaturan tidak bisa disimpan di perangkat ini");
    }
  }

  function categoryOf(node) {
    var label = (node.getAttribute("aria-label") || "").trim();
    var text = (node.textContent || "").trim();
    if (node.getAttribute("data-fk-hud") === "island-info") return "island";
    if (node.getAttribute("data-fk-hud") === "joystick") return "joystick";
    if (node.getAttribute("data-fk-hud") === "fishing") return "fishing";
    if (label === "Buka profil") return "player";
    if (label === "Chat" || label === "Mikrofon" || label === "Suara" || label === "Emoji") return "social";
    if (label === "Pulau" || label === "Global" || text === "Global") return "island";
    if (label === "Pengaturan") return "settings";
    if (isFishingAction(node, text)) return "fishing";
    if (/^(Joran|Umpan|Ransel|Buff|Toko|Menu)$/.test(text) ||
        /^(Joran|Umpan|Ransel|Buff|Toko|Menu)$/.test(label) || label === "Slot umpan") return "shortcuts";
    return "";
  }

  function applyHudSettings() {
    var counts = {};
    document.querySelectorAll("button,[role=button],[data-fk-hud=island-info],[data-fk-hud=joystick]").forEach(function (node) {
      var category = categoryOf(node);
      if (!category) return;
      node.setAttribute("data-fk-hud", category);
      var index = counts[category] || 0;
      counts[category] = index + 1;
      var id = category + "-" + index;
      var name = node.getAttribute("aria-label") || node.getAttribute("data-fk-hud-name") || (category === "joystick" ? "Analog" : node.textContent.trim());
      node.setAttribute("data-fk-hud-name", (name || category).replace(/\s+/g, " ").slice(0, 32));
      node.setAttribute("data-fk-hud-id", id);
      node.toggleAttribute("data-fk-hud-hidden", !state.hudVisible[category]);
      node.toggleAttribute("data-fk-hud-layout", state.layoutMode);
      node.toggleAttribute("data-fk-hud-selected", state.layoutMode && state.selectedHudId === id);
      node.style.setProperty("--fk-hud-scale", String(state.hudScale * (state.hudSizes[id] || 1)));
      var pos = state.hudPositions[id];
      node.style.translate = pos ? pos.x + "px " + pos.y + "px" : "";
    });
    mapLaunch.toggleAttribute("data-fk-hud-hidden", !state.hudVisible.map);
    mapLaunch.toggleAttribute("data-fk-hud-layout", state.layoutMode);
    mapLaunch.setAttribute("data-fk-hud", "map");
    mapLaunch.setAttribute("data-fk-hud-name", "Peta lokasi");
    mapLaunch.toggleAttribute("data-fk-hud-selected", state.layoutMode && state.selectedHudId === "map");
    mapLaunch.style.setProperty("--fk-hud-scale", String(state.hudScale * (state.hudSizes.map || 1)));
    mapLaunch.style.translate = state.hudPositions.map ? state.hudPositions.map.x + "px " + state.hudPositions.map.y + "px" : "";
  }

  var settingsModal = el("div", "fk-settings-modal");
  settingsModal.setAttribute("role", "dialog");
  settingsModal.setAttribute("aria-modal", "true");
  settingsModal.setAttribute("aria-label", "Pengaturan game");
  settingsModal.innerHTML =
    '<section class="fk-settings-panel">' +
      '<header class="fk-settings-header"><div><span class="fk-settings-kicker">FISH KITA · PENGATURAN</span><h2>Atur permainanmu</h2><p>Sesuaikan tampilan dan kontrol sesuai gaya main.</p></div><button type="button" class="fk-settings-close" aria-label="Tutup pengaturan">✕</button></header>' +
      '<nav class="fk-settings-tabs" aria-label="Kategori pengaturan"><button type="button" data-tab="game">🎮 Game</button><button type="button" data-tab="hud">▦ HUD</button></nav>' +
      '<div class="fk-settings-content">' +
        '<div class="fk-settings-page" data-page="game">' +
          '<div class="fk-settings-section"><h3>Tampilan</h3><p>Mode hemat membantu menjaga performa di perangkat menengah.</p><div class="fk-quality" role="group" aria-label="Kualitas grafis"><button type="button" data-quality="low">Hemat</button><button type="button" data-quality="auto">Otomatis</button><button type="button" data-quality="high">Maksimal</button></div></div>' +
          '<div class="fk-settings-row"><span><b>Efek suara</b><small>Suara tangkapan dan suasana</small></span><button type="button" class="fk-switch" data-setting="sound" role="switch" aria-checked="true"></button></div>' +
          '<div class="fk-settings-row"><span><b>Getaran</b><small>Umpan balik saat ikan menyambar</small></span><button type="button" class="fk-switch" data-setting="vibration" role="switch"></button></div>' +
          '<button type="button" class="fk-settings-action" data-action="fullscreen">⛶ <span>Layar penuh landscape<small>Mode miring untuk tampilan lebar</small></span><b>›</b></button>' +
          '<button type="button" class="fk-settings-action" data-action="leave">↩ <span>Keluar dari game<small>Kembali ke pilihan pulau</small></span><b>›</b></button>' +
        '</div>' +
        '<div class="fk-settings-page" data-page="hud" hidden>' +
          '<div class="fk-hud-scale"><div><b>Ukuran HUD</b><small><span data-scale-label>100</span>% · simpan otomatis</small></div><input type="range" min="75" max="125" step="5" value="100" aria-label="Ukuran HUD"></div>' +
          '<div class="fk-settings-section fk-hud-layout-section"><h3>Elemen layar</h3><p>Tampilkan hanya yang kamu perlukan. Perubahan langsung diterapkan.</p><div class="fk-hud-options">' +
            '<button type="button" class="fk-hud-toggle" data-hud="player"><span>👤</span><span><b>Profil & level</b><small>Info pemain di sudut atas</small></span><i></i></button>' +
            '<button type="button" class="fk-hud-toggle" data-hud="social"><span>💬</span><span><b>Tombol sosial</b><small>Chat, suara, dan emoji</small></span><i></i></button>' +
            '<button type="button" class="fk-hud-toggle" data-hud="island"><span>🏝️</span><span><b>Info pulau</b><small>Nama pulau dan jumlah pemain</small></span><i></i></button>' +
            '<button type="button" class="fk-hud-toggle" data-hud="shortcuts"><span>🎒</span><span><b>Tombol cepat</b><small>Joran, umpan, tas, dan toko</small></span><i></i></button>' +
            '<button type="button" class="fk-hud-toggle" data-hud="fishing"><span>🎣</span><span><b>Tombol mancing</b><small>Aksi lempar dan tarik kail</small></span><i></i></button>' +
            '<button type="button" class="fk-hud-toggle" data-hud="joystick"><span>🕹️</span><span><b>Analog</b><small>Kontrol gerak di kiri bawah</small></span><i></i></button>' +
            '<button type="button" class="fk-hud-toggle" data-hud="map"><span>🗺️</span><span><b>Tombol peta</b><small>Akses cepat ke peta lokasi</small></span><i></i></button>' +
          '</div></div>' +
          '<div class="fk-hud-edit"><div><b>Editor tata letak</b><small>Ketuk elemen, geser, lalu ubah ukuran satu per satu.</small></div><button type="button" data-action="layout">Buka editor</button></div>' +
          '<button type="button" class="fk-settings-reset" data-action="reset-hud">Pulihkan tata letak awal</button>' +
        '</div>' +
      '</div>' +
      '<footer class="fk-settings-footer"><span>Perubahan HUD tersimpan otomatis di perangkat ini.</span><button type="button" class="fk-done">Selesai</button></footer>' +
    '</section>';
  document.body.appendChild(settingsModal);

  var hudEditor = el("div", "fk-hud-editor");
  hudEditor.setAttribute("role", "dialog");
  hudEditor.setAttribute("aria-modal", "true");
  hudEditor.setAttribute("aria-label", "Editor tata letak HUD");
  hudEditor.innerHTML =
    '<section class="fk-hud-editor-tools">' +
      '<header class="fk-hud-editor-header"><div><span class="fk-hud-editor-kicker">TATA LETAK KUSTOM</span><strong>Atur HUD</strong><small>Ketuk untuk memilih, seret untuk memindahkan. Sembunyikan panel jika menutupi HUD.</small></div><div class="fk-hud-editor-actions"><button type="button" data-editor-action="compact" aria-label="Sembunyikan panel HUD">−</button><button type="button" data-editor-action="done" aria-label="Selesai mengatur HUD">✓</button></div></header>' +
      '<div class="fk-hud-editor-selected"><span class="fk-hud-editor-dot"></span><span>Elemen dipilih</span><b data-editor-name>Pilih elemen di layar</b><strong data-editor-size>—</strong></div>' +
      '<div class="fk-hud-editor-size"><button type="button" data-size-step="-10" aria-label="Perkecil HUD">−</button><input type="range" min="50" max="200" step="5" value="100" aria-label="Ukuran elemen HUD" disabled><button type="button" data-size-step="10" aria-label="Perbesar HUD">+</button></div>' +
      '<div class="fk-hud-editor-footer"><span>Ukuran elemen <b>50–200%</b> · perubahan tersimpan otomatis</span><button type="button" data-editor-action="reset-one" disabled>Reset elemen</button></div>' +
    '</section>';
  document.body.appendChild(hudEditor);

  var nativeSettingsButton = null;
  var allowNativeSettings = false;
  function closeSettings() {
    settingsModal.classList.remove("on");
    state.layoutMode = false;
    document.documentElement.classList.remove("fk-hud-edit-mode");
    hudEditor.classList.remove("on");
    hudEditor.classList.remove("compact");
    applyHudSettings();
  }
  function renderSettings() {
    settingsModal.querySelectorAll("[data-tab]").forEach(function (button) {
      button.classList.toggle("active", button.dataset.tab === state.tab);
    });
    settingsModal.querySelectorAll("[data-page]").forEach(function (page) {
      page.hidden = page.dataset.page !== state.tab;
    });
    settingsModal.querySelectorAll("[data-quality]").forEach(function (button) {
      button.classList.toggle("active", button.dataset.quality === state.graphics);
    });
    settingsModal.querySelectorAll('[data-setting="vibration"]').forEach(function (button) {
      button.classList.toggle("on", state.vibration);
      button.setAttribute("aria-checked", String(state.vibration));
    });
    var soundButton = document.querySelector('button[aria-label="Suara"]');
    var soundSetting = settingsModal.querySelector('[data-setting="sound"]');
    if (soundSetting) {
      var soundOn = !soundButton || soundButton.style.opacity !== "0.5";
      soundSetting.classList.toggle("on", soundOn);
      soundSetting.setAttribute("aria-checked", String(soundOn));
    }
    settingsModal.querySelectorAll("[data-hud]").forEach(function (button) {
      var active = state.hudVisible[button.dataset.hud];
      button.classList.toggle("on", active);
      button.setAttribute("aria-pressed", String(active));
    });
    var slider = settingsModal.querySelector('input[type="range"]');
    slider.value = String(Math.round(state.hudScale * 100));
    settingsModal.querySelector("[data-scale-label]").textContent = String(Math.round(state.hudScale * 100));
    var layoutButton = settingsModal.querySelector('[data-action="layout"]');
    layoutButton.textContent = "Buka editor";
  }

  function openSettings(tab) {
    state.tab = tab || "game";
    renderSettings();
    applyHudSettings();
    settingsModal.classList.add("on");
  }

  function updateHudEditorControls() {
    var target = state.selectedHudId === "map"
      ? mapLaunch
      : state.selectedHudId
        ? document.querySelector('[data-fk-hud-id="' + state.selectedHudId + '"]')
        : null;
    var slider = hudEditor.querySelector('input[type="range"]');
    var stepButtons = hudEditor.querySelectorAll("[data-size-step]");
    var resetButton = hudEditor.querySelector('[data-editor-action="reset-one"]');
    if (!target) {
      hudEditor.querySelector("[data-editor-name]").textContent = "Pilih elemen di layar";
      hudEditor.querySelector("[data-editor-size]").textContent = "—";
      slider.disabled = true;
      stepButtons.forEach(function (button) { button.disabled = true; });
      resetButton.disabled = true;
      return;
    }
    var name = target.getAttribute("data-fk-hud-name") || "Elemen HUD";
    var size = state.hudSizes[state.selectedHudId] || 1;
    hudEditor.querySelector("[data-editor-name]").textContent = name;
    hudEditor.querySelector("[data-editor-size]").textContent = Math.round(size * 100) + "%";
    slider.value = String(Math.round(size * 100));
    slider.disabled = false;
    stepButtons.forEach(function (button) { button.disabled = false; });
    resetButton.disabled = false;
  }

  function selectHudTarget(target) {
    var id = target.getAttribute("data-fk-hud-id") || "map";
    state.selectedHudId = id;
    document.querySelectorAll("[data-fk-hud-selected]").forEach(function (node) {
      node.removeAttribute("data-fk-hud-selected");
    });
    target.setAttribute("data-fk-hud-selected", "true");
    updateHudEditorControls();
  }

  function startHudEditor() {
    state.layoutMode = true;
    state.selectedHudId = null;
    settingsModal.classList.remove("on");
    document.documentElement.classList.add("fk-hud-edit-mode");
    hudEditor.classList.add("on");
    hudEditor.classList.remove("compact");
    applyHudSettings();
    updateHudEditorControls();
  }

  function finishHudEditor() {
    state.layoutMode = false;
    document.documentElement.classList.remove("fk-hud-edit-mode");
    hudEditor.classList.remove("on");
    hudEditor.classList.remove("compact");
    applyHudSettings();
    persistSettings();
    openSettings("hud");
  }

  function setSelectedHudSize(value) {
    if (!state.selectedHudId) return;
    var size = Math.max(.5, Math.min(2, value));
    state.hudSizes[state.selectedHudId] = size;
    applyHudSettings();
    updateHudEditorControls();
    persistSettings();
  }

  window.addEventListener("click", function (event) {
    if (!state.layoutMode || (event.target.closest && event.target.closest(".fk-hud-editor-tools"))) return;
    event.preventDefault();
    event.stopImmediatePropagation();
  }, true);

  document.addEventListener("click", function (event) {
    var trigger = event.target.closest && event.target.closest('button[aria-label="Pengaturan"]');
    if (!trigger || trigger.id === "mgear" || allowNativeSettings) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    nativeSettingsButton = trigger;
    openSettings();
  }, true);

  settingsModal.addEventListener("click", function (event) {
    var button = event.target.closest && event.target.closest("button");
    if (!button) return;
    if (button.hasAttribute("data-tab")) {
      state.tab = button.dataset.tab;
      renderSettings();
      return;
    }
    if (button.dataset.quality) {
      state.graphics = button.dataset.quality;
      try {
        localStorage.setItem("komikita-perf", state.graphics);
        if (state.graphics === "low") {
          document.documentElement.setAttribute("data-perf", "low");
          document.documentElement.setAttribute("data-fk-perf", "low");
        } else {
          document.documentElement.removeAttribute("data-perf");
          document.documentElement.removeAttribute("data-fk-perf");
        }
      } catch (_) {
        showToast("Mode grafis tidak bisa disimpan");
      }
      renderSettings();
      showToast("Mode grafis diubah ke " + (state.graphics === "low" ? "Hemat" : state.graphics === "high" ? "Maksimal" : "Otomatis"));
      return;
    }
    if (button.dataset.setting === "sound") {
      var sound = document.querySelector('button[aria-label="Suara"]');
      if (sound) sound.click();
      setTimeout(renderSettings, 50);
      return;
    }
    if (button.dataset.setting === "vibration") {
      state.vibration = !state.vibration;
      persistSettings();
      renderSettings();
      showToast(state.vibration ? "Getaran dinyalakan" : "Getaran dimatikan");
      return;
    }
    if (button.dataset.hud) {
      state.hudVisible[button.dataset.hud] = !state.hudVisible[button.dataset.hud];
      persistSettings();
      applyHudSettings();
      renderSettings();
      return;
    }
    if (button.dataset.action === "fullscreen") {
      closeSettings();
      var fsRequest = document.documentElement.requestFullscreen;
      if (!fsRequest) {
        showToast("Layar penuh tidak didukung di browser ini");
        return;
      }
      var fsPromise;
      try {
        fsPromise = fsRequest.call(document.documentElement, { navigationUI: "hide" });
      } catch (_) {
        showToast("Browser menolak layar penuh");
        return;
      }
      fsPromise.then(function () {
        var orientation = screen.orientation;
        if (!orientation || typeof orientation.lock !== "function") {
          showToast("Layar penuh aktif; rotasi mengikuti perangkat");
          return;
        }
        var lockPromise;
        try {
          lockPromise = orientation.lock("landscape");
        } catch (_) {
          showToast("Layar penuh aktif; rotasi mengikuti perangkat");
          return;
        }
        lockPromise.then(function () {
          showToast("Mode landscape layar penuh aktif");
        }, function () {
          showToast("Layar penuh aktif; rotasi diatur perangkat");
        });
      }, function () {
        showToast("Browser menolak layar penuh");
      });
      return;
    }
    if (button.dataset.action === "leave") {
      closeSettings();
      if (!nativeSettingsButton || !nativeSettingsButton.isConnected) {
        showToast("Gunakan tombol Keluar di menu game");
        return;
      }
      setTimeout(function () {
        allowNativeSettings = true;
        nativeSettingsButton.click();
        allowNativeSettings = false;
        setTimeout(function () {
          var leave = Array.from(document.querySelectorAll("button")).find(function (candidate) {
            return (candidate.textContent || "").trim() === "Keluar dari game";
          });
          if (leave) leave.click();
        }, 80);
      }, 50);
      return;
    }
    if (button.dataset.action === "layout") {
      startHudEditor();
      return;
    }
    if (button.dataset.action === "reset-hud") {
      state.hudScale = 1;
      state.hudPositions = {};
      state.hudSizes = {};
      Object.keys(state.hudVisible).forEach(function (key) { state.hudVisible[key] = true; });
      persistSettings();
      applyHudSettings();
      renderSettings();
      showToast("Tata letak HUD dipulihkan");
      return;
    }
    if (button.classList.contains("fk-settings-close") || button.classList.contains("fk-done")) {
      closeSettings();
    }
  });

  settingsModal.querySelector('input[type="range"]').addEventListener("input", function (event) {
    state.hudScale = Math.max(.75, Math.min(1.25, Number(event.target.value) / 100));
    applyHudSettings();
    settingsModal.querySelector("[data-scale-label]").textContent = String(Math.round(state.hudScale * 100));
    persistSettings();
  });
  settingsModal.addEventListener("click", function (event) {
    if (event.target === settingsModal) closeSettings();
  });
  document.addEventListener("keydown", function (event) {
    if (event.key !== "Escape") return;
    if (hudEditor.classList.contains("on")) finishHudEditor();
    else if (settingsModal.classList.contains("on")) closeSettings();
  });

  hudEditor.addEventListener("click", function (event) {
    var button = event.target.closest && event.target.closest("button");
    if (!button) return;
    if (button.dataset.editorAction === "compact") {
      var compact = hudEditor.classList.toggle("compact");
      button.textContent = compact ? "+" : "−";
      button.setAttribute("aria-label", compact ? "Tampilkan kontrol editor HUD" : "Sembunyikan panel HUD");
      return;
    }
    if (button.dataset.editorAction === "done") {
      finishHudEditor();
      return;
    }
    if (button.dataset.editorAction === "reset-one" && state.selectedHudId) {
      state.hudSizes[state.selectedHudId] = 1;
      delete state.hudPositions[state.selectedHudId];
      applyHudSettings();
      updateHudEditorControls();
      persistSettings();
      return;
    }
    if (button.dataset.sizeStep && state.selectedHudId) {
      var current = state.hudSizes[state.selectedHudId] || 1;
      setSelectedHudSize(current + Number(button.dataset.sizeStep) / 100);
    }
  });
  hudEditor.querySelector('input[type="range"]').addEventListener("input", function (event) {
    setSelectedHudSize(Number(event.target.value) / 100);
  });

  var drag = null;
  window.addEventListener("pointerdown", function (event) {
    if (!state.layoutMode || !hudEditor.classList.contains("on")) return;
    if (event.target.closest && event.target.closest(".fk-hud-editor-tools")) return;
    var target = event.target.closest && event.target.closest("[data-fk-hud-id],[data-fk-hud='map']");
    if (!target || target.hasAttribute("data-fk-hud-hidden")) {
      event.preventDefault();
      event.stopPropagation();
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    selectHudTarget(target);
    var id = target.getAttribute("data-fk-hud-id") || "map";
    var savedPos = state.hudPositions[id] || { x: 0, y: 0 };
    var rect = target.getBoundingClientRect();
    drag = {
      target: target,
      id: id,
      startX: event.clientX,
      startY: event.clientY,
      x: savedPos.x,
      y: savedPos.y,
      baseLeft: rect.left - savedPos.x,
      baseTop: rect.top - savedPos.y,
      width: rect.width,
      height: rect.height
    };
    target.classList.add("fk-dragging");
  }, true);
  window.addEventListener("pointermove", function (event) {
    if (!drag) return;
    event.preventDefault();
    var x = Math.round(drag.x + event.clientX - drag.startX);
    var y = Math.round(drag.y + event.clientY - drag.startY);
    x = Math.max(-drag.baseLeft, Math.min(window.innerWidth - drag.baseLeft - drag.width, x));
    y = Math.max(-drag.baseTop, Math.min(window.innerHeight - drag.baseTop - drag.height, y));
    drag.target.style.translate = x + "px " + y + "px";
    state.hudPositions[drag.id] = { x: x, y: y };
  }, true);
  function finishHudDrag() {
    if (!drag) return;
    drag.target.classList.remove("fk-dragging");
    drag = null;
    persistSettings();
  }
  window.addEventListener("pointerup", finishHudDrag, true);
  window.addEventListener("pointercancel", finishHudDrag, true);
  applyHudSettings();
})();

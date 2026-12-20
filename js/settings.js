/* Pengaturan cepat (grafis, getar, FPS), notifikasi koneksi, dan layar error */
(function(){var L=localStorage,K="komikita-perf",ce=function(t,c,h){var e=document.createElement(t);if(c)e.className=c;if(h)e.innerHTML=h;return e};
var ov=navigator.vibrate&&navigator.vibrate.bind(navigator);if(ov)navigator.vibrate=function(p){return L.getItem("mancing-vib")==="0"?false:ov(p)};
var tt=ce("div");tt.id="mtoast";document.body.appendChild(tt);function toast(m){tt.textContent=m;tt.classList.add("on");clearTimeout(tt.h);tt.h=setTimeout(function(){tt.classList.remove("on")},2200)}
addEventListener("offline",function(){toast("📴 Offline, progres disimpan di HP")});addEventListener("online",function(){toast("✅ Tersambung lagi")});
var fps=ce("div");fps.id="mfps";document.body.appendChild(fps);var fr=0,lt=performance.now();(function f(n){fr++;if(n-lt>=1000){if(fps.style.display==="block")fps.textContent=fr+" FPS";fr=0;lt=n}requestAnimationFrame(f)})(lt);
var g=ce("button",0,"⚙️");g.id="mgear";g.setAttribute("aria-label","Pengaturan");var m=ce("div");m.id="mset";document.body.append(g,m);
function seg(k,opts,cur){return '<div class="s">'+opts.map(function(o){return '<button data-k="'+k+'" data-v="'+o[0]+'" class="'+(cur===o[0]?"a":"")+'">'+o[1]+'</button>'}).join("")+'</div>'}
function render(){var q=L.getItem(K)||"auto",v=L.getItem("mancing-vib")!=="0",f=L.getItem("mancing-fps")==="1";m.innerHTML='<div class="c"><h3>⚙️ Pengaturan</h3><div class="r"><span>Grafis</span>'+seg("q",[["low","Hemat"],["auto","Auto"],["high","Maks"]],q)+'</div><div class="r"><span>Getar</span>'+seg("v",[["1","On"],["0","Off"]],v?"1":"0")+'</div><div class="r"><span>Tampilkan FPS</span>'+seg("f",[["1","On"],["0","Off"]],f?"1":"0")+'</div><button class="w" data-k="r">🔄 Muat ulang game</button><button class="w" data-k="x">Tutup</button></div>';fps.style.display=f?"block":"none"}
g.onclick=function(){render();m.classList.add("on");g.classList.add("on")};
function close(){m.classList.remove("on");g.classList.remove("on")}
m.onclick=function(e){var b=e.target.closest("button"),k=b&&b.dataset.k;if(!b){if(e.target===m)close();return}
if(k==="x")return close();if(k==="r")return location.reload();
if(k==="q"){L.setItem(K,b.dataset.v);render();toast("Grafis diubah, memuat ulang…");setTimeout(function(){location.reload()},700);return}
if(k==="v")L.setItem("mancing-vib",b.dataset.v);if(k==="f")L.setItem("mancing-fps",b.dataset.v);render();if(k==="v"&&b.dataset.v==="1"&&ov)ov(30)};
render();
var shown=0;function crash(){if(shown)return;var r=document.getElementById("root");if(r&&r.childElementCount>0)return;shown=1;var c=ce("div",0,'<div style="font-size:54px">🐟💥</div><h3 style="margin:10px 0 4px">Game gagal dimuat</h3><p style="color:#A9A7B8;font-size:13px;margin:0 0 16px">Coba muat ulang. Progres kamu aman.</p><button onclick="location.reload()" style="border:0;border-radius:14px;padding:12px 24px;background:#FF6B6B;color:#fff;font:700 15px system-ui">Muat ulang</button>');c.style.cssText="position:fixed;inset:0;z-index:99999;display:flex;flex-direction:column;align-items:center;justify-content:center;background:#1B1A20;color:#fff;font-family:system-ui;text-align:center";document.body.appendChild(c)}
addEventListener("error",function(){setTimeout(crash,4000)});addEventListener("unhandledrejection",function(){setTimeout(crash,4000)})})();

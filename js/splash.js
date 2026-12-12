/* Alur masuk: layar judul Fish Kita -> kartu loading pulau -> game. Tombol Main menekan tombol asli game. */
(function(){var sp=document.getElementById("splash"),r=document.getElementById("root");if(!sp||!r)return;
var Q=new URLSearchParams(location.search),nm=(Q.get("name")||"Pemain").slice(0,24),ct=sp.querySelector(".ct"),t0=Date.now(),started=0,
tips=["Tahan layar untuk menarik ikan 🎣","Umpan bikin ikan langka lebih sering muncul","Naik level untuk membuka joran dan pulau baru","Combo beruntun menambah bonus hadiah"];
function E(t,c,h){var e=document.createElement(t);if(c)e.className=c;if(h!=null)e.innerHTML=h;return e}
function esc(s){return String(s).replace(/[&<>"]/g,function(c){return{"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[c]})}
var t1=E("div","t1");[].slice.call(ct.children).filter(function(e){return e.classList.contains("ld")||e.tagName==="P"}).forEach(function(e){t1.appendChild(e)});ct.appendChild(t1);
var p=t1.querySelector("p");if(p)p.textContent=tips[Math.floor(Math.random()*tips.length)];
var t2=E("div","t2");var mb=E("button","mb","🎣 Main<small>🎲 Pulau acak yang masih ada tempat</small>");
t2.append(mb,E("div","gr","👋 Halo, <b>"+esc(nm)+"</b>! Siap mancing?"),E("div","cp","<span>🐟 Ratusan ikan</span><span>🏝️ Pulau misterius</span><span>👥 Mabar 25 orang</span>"));ct.appendChild(t2);
var il=E("div","il");sp.appendChild(il);
var ld=E("div");ld.id="ldc";ld.innerHTML='<div style="font-size:42px">🏝️</div><h2>Menyiapkan pulau…</h2><div class="pb"><i></i></div><div class="dt">• • •</div><p></p>';document.body.appendChild(ld);
function btns(){return[].slice.call(r.querySelectorAll("button"))}
function byText(t){return btns().filter(function(b){return b.textContent.trim()===t})[0]}
function loaderUp(){return !!r.querySelector('[style*="z-index: 90"]')}
function inGame(){return !byText("Main!")&&!!r.querySelector("canvas")&&!loaderUp()}
function islands(){var all=btns().filter(function(b){return b.textContent.trim()==="Masuk"}).slice(1),rows=[];all.forEach(function(b){var row=b.parentElement,tx=(row&&row.innerText||"").split("\n").map(function(s){return s.trim()}).filter(function(s){return s&&s!=="Masuk"});if(tx.length)rows.push({b:b,n:tx[0].replace(/^\S*\s?/,function(m){return m}),c:tx[1]||""})});return rows}
function fill(){var rows=islands();if(!rows.length)return;il.innerHTML='<h4>🏝️ Pilih pulau<em>'+rows.length+'</em></h4><div class="ls"></div>';var ls=il.querySelector(".ls");rows.forEach(function(x){var it=E("div","it",'<div>'+esc(x.n)+'<small>👥 '+esc(x.c)+'</small></div>'),g=E("button",0,"Gabung");g.onclick=function(){go(x.b,x.n)};it.appendChild(g);ls.appendChild(it)});il.classList.add("has");sp.classList.add("hp")}
function go(target,name){if(started)return;started=1;var h=ld.querySelector("h2"),bar=ld.querySelector(".pb i"),pp=ld.querySelector("p");h.textContent=name?"🏝️ "+name.replace(/^[^\wÀ-ÿ]+/,""):"Mencari pulau…";pp.textContent=tips[Math.floor(Math.random()*tips.length)];ld.classList.remove("off");ld.classList.add("on");bar.style.width="12%";
var w=12,iv=setInterval(function(){w=Math.min(90,w+Math.random()*9);bar.style.width=w+"%"},400);try{navigator.vibrate&&navigator.vibrate(20)}catch(e){}
setTimeout(function(){(target||byText("Main!")||{click:function(){}}).click()},250);
var tm=Date.now(),since=0,chk=setInterval(function(){var ok=inGame();if(ok){if(!since)since=Date.now()}else since=0;
if((ok&&Date.now()-since>900)||Date.now()-tm>20000){clearInterval(chk);clearInterval(iv);bar.style.width="100%";
setTimeout(function(){requestAnimationFrame(function(){requestAnimationFrame(function(){ld.classList.add("off");setTimeout(function(){sp.classList.add("off")},120);setTimeout(function(){ld.remove();sp.remove()},900)})})},380)}},120)}
mb.onclick=function(){go(null,null)};
function ready(){var w=Math.max(0,900-(Date.now()-t0));setTimeout(function(){sp.classList.add("rd");fill();var n=0,iv=setInterval(function(){fill();if(++n>20)clearInterval(iv)},500)},w)}
if(r.childElementCount>0&&byText("Main!"))ready();else{var o=new MutationObserver(function(){if(byText("Main!")){o.disconnect();ready()}else if(inGame()&&!started){o.disconnect();sp.classList.add("off");setTimeout(function(){sp.remove()},600)}});o.observe(r,{childList:true,subtree:true})}
setTimeout(function(){if(!started&&!sp.classList.contains("rd")){sp.classList.add("off")}},15000)})();

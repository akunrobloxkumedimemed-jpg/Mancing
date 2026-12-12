/* Layar pembuka gelap: tampil sampai game selesai dirender */
(function(){var sp=document.getElementById("splash"),r=document.getElementById("root"),t0=Date.now(),tips=["Tahan layar untuk menarik ikan 🎣","Ikan langka muncul lebih sering saat ada umpan","Naikkan level untuk membuka joran baru","Combo beruntun menambah bonus hadiah"],p=sp&&sp.querySelector("p");if(!sp)return;if(p)p.textContent=tips[Math.floor(Math.random()*tips.length)];
function hide(){sp.classList.add("off");setTimeout(function(){sp.remove()},600)}
function chk(){if(r&&r.childElementCount>0){var w=Math.max(0,700-(Date.now()-t0));setTimeout(function(){requestAnimationFrame(function(){requestAnimationFrame(hide)})},w);return 1}}
if(!chk()){var o=new MutationObserver(function(){if(chk())o.disconnect()});o.observe(r,{childList:true})}
setTimeout(hide,12000)})();

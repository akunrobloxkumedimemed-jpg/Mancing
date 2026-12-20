/* Mengarahkan src gambar ke file di /assets */
(function(){var A=window.__ASSETS||{};function m(u){if(typeof u!=='string')return u;var k=u.split('?')[0];return A[k]||u}
var d=Object.getOwnPropertyDescriptor(HTMLImageElement.prototype,'src');Object.defineProperty(HTMLImageElement.prototype,'src',{get:d.get,set:function(v){d.set.call(this,m(v))},configurable:true});
var sa=Element.prototype.setAttribute;Element.prototype.setAttribute=function(n,v){if((n==='src'||n==='href'||n==='xlink:href')&&(this.tagName==='IMG'||this.tagName==='image'||this.tagName==='IMAGE'))v=m(v);return sa.call(this,n,v)};})();

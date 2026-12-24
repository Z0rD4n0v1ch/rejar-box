// Стальной шершень — офлайн-кэш ТОЛЬКО для папки games/shershen/ (корень сайта не трогает).
// При обновлении игры меняй VERSION.
const VERSION='shershen-v45';
const FILES=['../../hub/activity.js','../../hub/pad.js','art/scout.png','art/heavy.png','art/infantry.png','art/bunker.png','art/deck.png','art/depot.png','art/blast0.png','art/blast1.png','art/blast2.png','art/blast3.png','art/blast4.png','art/blast5.png','art/blast6.png','art/blast7.png','art/bomb.png','art/brass.png','art/bullets.png','art/grip.png','art/jump.png','art/missile.png','art/socket.png','art/steel.png','art/sunset.png','./','./index.html','./manifest.webmanifest','./cover.png','./icon-192.png','./icon-512.png'];
self.addEventListener('install',e=>{e.waitUntil(caches.open(VERSION).then(c=>c.addAll(FILES)).then(()=>self.skipWaiting()));});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>(k.startsWith('shershen-')||k.startsWith('hornet-'))&&k!==VERSION).map(k=>caches.delete(k)))).then(()=>self.clients.claim()));});
self.addEventListener('fetch',e=>{
  const r=e.request;if(r.method!=='GET')return;const url=new URL(r.url);
  if(url.origin===location.origin){
    if(!url.pathname.startsWith(new URL('./',self.registration.scope).pathname))return; // чужие адреса — мимо
    // всегда спрашиваем сервер (no-cache), кэш — только без интернета
    e.respondWith(fetch(r,{cache:'no-cache'}).then(res=>{if(res.ok){const cp=res.clone();caches.open(VERSION).then(c=>c.put(r,cp));}return res;})
      .catch(()=>caches.match(r,{ignoreSearch:true}).then(m=>m||caches.match('./index.html'))));
  }else if(url.hostname.endsWith('googleapis.com')||url.hostname.endsWith('gstatic.com')){
    e.respondWith(caches.match(r).then(m=>m||fetch(r).then(res=>{const cp=res.clone();caches.open(VERSION).then(c=>c.put(r,cp));return res;})));
  }
});

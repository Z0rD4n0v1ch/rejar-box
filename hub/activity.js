(()=>{
 const ids=['shershen','petlya','strazha'];
 const key='rejar:activity1';
 const valid=n=>Number.isSafeInteger(n)&&n>=0;
 function read(){
   let raw;
   try{raw=JSON.parse(localStorage.getItem(key))}catch{}
   const games=ids.map((_,i)=>{
     const g=raw?.games?.[i];
     return valid(g?.ms)&&valid(g?.runs)?g:{ms:0,runs:0};
   });
   const recent=Array.isArray(raw?.recent)?raw.recent.filter(s=>valid(s?.game)&&s.game<ids.length&&valid(s.ms)&&valid(s.at)&&s.at<8640000000000000).slice(0,10):[];
   return {games,recent};
 }
 window.readActivity=read;
 const game=ids.indexOf(location.pathname.match(/\/games\/([^/]+)\//)?.[1]);
 if(game<0)return;
 const session={game,at:Date.now(),ms:0,id:Date.now()+'-'+Math.random()};
 let started=false,since=null;
 function checkpoint(){
   const now=performance.now(),delta=since===null?0:Math.max(0,Math.round(now-since));
   if(started&&!delta)return;
   const data=read(),g=data.games[game];
   if(!started){g.runs++;data.recent.unshift(session);data.recent.length=Math.min(10,data.recent.length)}
   g.ms+=delta;
   const entry=data.recent.find(s=>s.id===session.id);
   if(entry)entry.ms+=delta;
   try{localStorage.setItem(key,JSON.stringify(data))}catch{return}
   started=true;since=now;
 }
 function stop(){
   if(since!==null){checkpoint();since=null}
 }
 function resume(){
   if(document.hidden||since!==null)return;
   since=performance.now();
   if(!started)checkpoint();
 }
 document.addEventListener('visibilitychange',()=>document.hidden?stop():resume());
 addEventListener('pagehide',stop);
 addEventListener('blur',stop);
 addEventListener('focus',resume);
 addEventListener('pageshow',resume);
 setInterval(()=>{if(since!==null)checkpoint()},5000);
 resume();
})();

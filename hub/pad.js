// One input path per host. The Android WebView already translates physical keys.
(()=>{
 const native=document.currentScript?.hasAttribute('data-native')||typeof window.rejarPad==='function', held=new Map();
 const arrows=['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'];
 const codes=['Space','KeyK','KeyJ','KeyL','KeyI','KeyQ','KeyI','KeyQ','Back','Escape',null,null,...arrows];
 const key=(code,down)=>document.dispatchEvent(new KeyboardEvent(down?'keydown':'keyup',{
   code,key:code==='Space'?' ':code.startsWith('Key')?code.slice(3).toLowerCase():code,bubbles:true,cancelable:true
 }));
 let visible=false,index=0,screen='',active=null,previous=new Set(),armed=false;
 function sync(id,initial=0){
   if(id!==screen){screen=id;index=initial}
 }
 function move(items,code){
   const b=items[index]||items[0], vertical=arrows.indexOf(code)<2;
   const sign=['ArrowUp','ArrowLeft'].includes(code)?-1:1;
   let best=Infinity,next=-1;
   items.forEach((v,i)=>{
     const x=v.x+v.w/2-b.x-b.w/2,y=v.y+v.h/2-b.y-b.h/2;
     const forward=sign*(vertical?y:x),side=Math.abs(vertical?x:y);
     if(forward<2)return;
     const score=forward+side*2;
     if(score<best){best=score;next=i}
   });
   index=next<0?(index+sign+items.length)%items.length:next;
 }
 function hub(c){
   const el=id=>document.getElementById(id);
   const dialog=document.querySelector('dialog[open]');
   if(dialog){
     if(['KeyK','Escape','Back'].includes(c))dialog.close();
     if(arrows.includes(c))dialog.scrollBy(0,c==='ArrowUp'||c==='ArrowLeft'?-110:110);
     return;
   }
   if(el('library')){
     if(c==='Escape'){el('aboutBtn')?.click();return}
     if(c==='KeyI'||c==='KeyK'||c==='Back')el('libraryBtn').click();
     else if(c==='KeyQ')el(el('trophies').hidden?'trophyBtn':'profileBtn').click();
     else if(!el('profile').hidden){
       const list=[...el('profile').querySelectorAll('[data-face],summary')];
       const pos=list.indexOf(document.activeElement);
       if(arrows.includes(c)){
         const delta={ArrowLeft:-1,ArrowRight:1,ArrowUp:-5,ArrowDown:5}[c];
         list[pos<0?0:Math.min(list.length-1,Math.max(0,pos+delta))].focus();
       }else if(c==='Space'&&pos>=0){list[pos].click();el('profile').querySelectorAll('[data-face],summary')[pos]?.focus()}
     }
     else if(el('library').hidden){
       if(arrows.includes(c))scrollBy(0,c==='ArrowUp'||c==='ArrowLeft'?-120:120);
     }else if(c==='Space')el('playBtn')?.click();
     else if(c==='KeyJ')document.querySelector('.more')?.click();
     else if(c==='KeyL')el('aboutBtn')?.click();
     else if(arrows.includes(c)){key(c,true);key(c,false)}
     return;
   }
   // Standalone test launcher
   const els=[...document.querySelectorAll('a[href],button:not(:disabled)')].filter(e=>e.getClientRects().length);
   if(!els.length)return;
   index=els.indexOf(document.activeElement);
   if(index<0)index=Math.max(0,els.findIndex(e=>e.matches('a[href*=petlya]')));
   if(c==='KeyK'||c==='KeyI')return document.querySelector('a[href="library.html"]')?.click();
   if(c==='Space')return els[index].click();
   if(arrows.includes(c))move(els.map(e=>{let b=e.getBoundingClientRect();return {x:b.x,y:b.y,w:b.width,h:b.height}}),c);
   els[index].focus();els[index].scrollIntoView({block:'nearest'});
 }
 function input(c,down){
   if(!down){
     const sent=held.get(c);held.delete(c);
     if(sent&&!Array.from(held.values()).includes(sent))key(sent,false);
     return;
   }
   if(document.hidden||held.has(c))return;
   visible=true;held.set(c,null);
   const game=window.rbGame;
   if(!game){hub(c);return}
   game.wake();
   if(game.special(c))return;
   const menu=game.menu();
   if(menu){
     sync(menu.id,menu.initial);
     const items=menu.items;
     if(!items.length)return;
     if(index>=items.length)index=0;
     if(arrows.includes(c))move(items,c);
     menu.select?.(index);
     if(c==='Space'){
       const b=items[index];(b.act||b.fn)();
     }
     return;
   }
   const sent=game.map(c);
   if(sent){held.set(c,sent);key(sent,true)}
 }
 function reset(){
   for(const c of [...held.keys()])input(c,false);
   previous.clear();active=null;armed=false;visible=false;
 }
 window.rbPad={
   draw(ctx){
     if(!visible)return;
     const m=window.rbGame.menu();if(!m){screen='';return}
     sync(m.id,m.initial);
     m.select?.(index);
     const b=m.items[index]||m.items[0];if(!b)return;
     ctx.save();ctx.strokeStyle='#0a111c';ctx.lineWidth=3;
     ctx.strokeRect(b.x+1,b.y+1,b.w-2,b.h-2);
     ctx.strokeStyle='#d3ff58';ctx.lineWidth=1.5;ctx.strokeRect(b.x+1,b.y+1,b.w-2,b.h-2);ctx.restore();
   },
   down:c=>held.has(c),show:()=>visible
 };
 window.rejarPad=input;
 addEventListener('pointerdown',()=>{visible=false},true);
 addEventListener('blur',reset);
 addEventListener('pagehide',reset);
 document.addEventListener('visibilitychange',reset);
 if(native||!navigator.getGamepads)return;
 function poll(){
   requestAnimationFrame(poll);
   if(document.hidden)return;
   let pads;try{pads=Array.from(navigator.getGamepads()).filter(p=>p&&p.connected!==false)}catch{reset();return}
   if(active!==null&&!pads.some(p=>p.index===active)){
     reset();window.rbGame?.lost();return;
   }
   for(const p of pads){
     if(active!==null&&p.index!==active)continue;
     const now=new Set();
     codes.forEach((c,i)=>{if(c&&p.buttons[i]?.pressed)now.add(c)});
     const axis=(v,c)=>{if(v>(previous.has(c) ? .32 : .52))now.add(c)};
     axis(-p.axes[0],'ArrowLeft');axis(p.axes[0],'ArrowRight');
     axis(-p.axes[1],'ArrowUp');axis(p.axes[1],'ArrowDown');
     if(!armed){if(!now.size)armed=true;continue}
     if(!now.size&&active===null)continue;
     active=p.index;
     for(const c of previous)if(!now.has(c))input(c,false);
     for(const c of now)if(!previous.has(c))input(c,true);
     previous=now;break;
   }
 }
 requestAnimationFrame(poll);
})();

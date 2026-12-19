(()=>{
 const game=location.pathname.startsWith('/games/');
 const transfer=location.pathname==='/transfer.html';
 function key(code,down){
   const key=code==='Space'?' ':code.startsWith('Key')?code.slice(3).toLowerCase():code;
   document.dispatchEvent(new KeyboardEvent(down?'keydown':'keyup',{code,key,bubbles:true,cancelable:true}));
 }
 if(window.RejarHaptic)Object.defineProperty(navigator,'vibrate',{configurable:true,value:value=>{
   const n=Array.isArray(value)?value[0]:value;
   if(n>0)RejarHaptic.pulse(Math.min(n,120));return true;
 }});
 function pause(){
   if(!game)return;
   dispatchEvent(new Event('blur'));
   window.pauseGame?.();
 }
 window.rejarPause=pause;
 document.addEventListener('visibilitychange',()=>{if(document.hidden)pause()});
 window.rejarBack=()=>{
   const dialog=document.querySelector('dialog[open]');
   if(dialog){dialog.close();return 'handled'}
   if(transfer)return 'home';
   if(!game){
     if(document.getElementById('library')?.hidden){document.getElementById('libraryBtn').click();return 'handled'}
     return 'exit';
   }
   pause();return 'game';
 };
 window.rejarPad=(code,down)=>{
   if(!game){
     if(!down)return;
     const dialog=document.querySelector('dialog[open]');
     if(dialog){if(code==='KeyK'||code==='Escape')dialog.close();else if(code==='ArrowDown'||code==='ArrowUp')dialog.scrollBy(0,code==='ArrowDown'?110:-110);return}
     if(transfer)return;
     if(code==='KeyI'||code==='KeyQ'){document.getElementById(code==='KeyI'?'libraryBtn':'trophyBtn').click();return}
     if(document.getElementById('library').hidden){
       if(code==='KeyK')document.getElementById('libraryBtn').click();
       if(code==='ArrowDown'||code==='ArrowUp')scrollBy(0,code==='ArrowDown'?110:-110);
       return;
     }
     if(code==='Space')document.getElementById('playBtn').click();
     else if(code==='KeyJ')document.querySelector('.more').click();
     else if(code.startsWith('Arrow')){key(code,true);key(code,false)}
     return;
   }
   if(window.padMenu?.(code,down))return;
   key(code,down);
 };
})();

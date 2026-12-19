// В меню платформера используем уже существующие экранные кнопки.
let padIndex=0,padScreen='',padVisible=false;
function padButtons(){return UI.filter(b=>b.fn&&b.w>=30&&b.h>=12)}
function padEnabled(){return !ST.dlg&&((ST.scene==='title'&&ST.menu!=='map')||!!ST.modal)}
function padCursor(){
 if(!padEnabled())return;
 const id=ST.scene+'-'+ST.menu+'-'+ST.modal;
 if(id!==padScreen){padScreen=id;padIndex=0}
 const buttons=padButtons();
 if(!padVisible||!buttons.length)return;
 const b=buttons[padIndex%buttons.length];
 ctx.save();ctx.strokeStyle='#ffdc70';ctx.lineWidth=1.5;ctx.strokeRect(b.x-2,b.y-2,b.w+4,b.h+4);ctx.restore();
}
window.padMenu=(code,down)=>{
 if(!padEnabled()||!down)return false;
 const a=padButtons();if(!a.length)return false;
 padVisible=true;
 if(code==='Space'){a[padIndex%a.length].fn();padIndex=0;return true}
 if(!code.startsWith('Arrow'))return false;
 padIndex=(padIndex+(code==='ArrowUp'||code==='ArrowLeft'?-1:1)+a.length)%a.length;
 return true;
};
addEventListener('pointerdown',()=>{padVisible=false});

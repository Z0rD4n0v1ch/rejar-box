(()=>{
'use strict';
const allowed=/^(rb_(?:profile|record)|hornet_(?:airframe|fit_(?:heli|scout|heavy)|mix_(?:mus|sfx|engine)|map_v1|ach|alpha|bank|btn|campaign|diff|endless|hi(?:2|_m[012]|_d[012]_m(?:10|[0-9]))?|lang|snd|stats|tut|unlock|upg|v6|vib)|petlya_(?:ach|cfg|fin|lang|save|snd)|strazha_(?:cp1_(?:[1-9]|1[0-5])|cfg|hints|mus|prog|snd))$/;
function current(){
 const data={};
 for(let i=0;i<localStorage.length;i++){const k=localStorage.key(i);if(allowed.test(k))data[k]=localStorage.getItem(k)}
 return data;
}
function describe(data){
 return [['rb','Профиль'],['hornet','Стальной шершень'],['petlya','Петля прилива'],['strazha','Ночная стража']].filter(([prefix])=>Object.keys(data).some(k=>k.startsWith(prefix+'_'))).map(row=>row[1]).join(' · ')||'Сохранений пока нет';
}

function decode(text){
  if(new TextEncoder().encode(text).length>2097152)throw Error('size');
  const parse=s=>JSON.parse(s,(k,v)=>{if(['__proto__','constructor','prototype'].includes(k))throw Error();return v});
  const obj=parse(text),data=obj.data;
  if(obj.format!=='RejarBox'||obj.version!==1||!data||Array.isArray(data)||typeof data!=='object'||!Object.keys(data).length)throw Error();
  for(const [k,v] of Object.entries(data)){
   if(!allowed.test(k)||typeof v!=='string')throw Error();
   const a=parse(v);
   if(k==='rb_profile'&&(!a||typeof a.name!=='string'||!a.name.trim()||a.name.length>20||!Number.isInteger(a.avatar)||a.avatar<0||a.avatar>9||!Number.isSafeInteger(a.st)))throw Error();
   if(k==='rb_record'&&(!a||!Object.entries({air:11,island:76,city:15,ends:3}).every(([id,max])=>Number.isInteger(a[id])&&a[id]>=0&&a[id]<=max)))throw Error();
   if(k.startsWith('strazha_cp1_')&&(!a||k!=='strazha_cp1_'+a.n||!Number.isInteger(a.cp)||!a.stage?.cps?.[a.cp]||
     ![a.time,a.elapsed,a.retries,a.alarms,a.counters].every(Number.isFinite)||!['e','i','cr','props'].every(key=>Array.isArray(a[key]))||!a.f||!a.td))throw Error();
   if(k==='strazha_prog'&&(!a?.m||!a?.parts||typeof a.m!=='object'||typeof a.parts!=='object'))throw Error();
   if(k==='petlya_save'&&(a?.v!==1||!a.f||!a.inv||typeof a.zone!=='string'||!Number.isInteger(a.st)))throw Error();
   if(k==='petlya_ach'&&!Array.isArray(a))throw Error();
   if(/^hornet_hi/.test(k)&&!Number.isFinite(a))throw Error();
  }

  return obj;
}
window.RBSave={current,describe,decode};
})();

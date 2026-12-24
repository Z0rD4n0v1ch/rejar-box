(()=>{
'use strict';
const bridge=window.RBCloud;
if(!bridge||!window.RBSave)return;
const {current,describe,decode}=RBSave,el=id=>document.getElementById(id);
const notice='rb.cloud.notice',ui=el('cloud'),ls=localStorage,base='rb.cloud.last',auto='rb.cloud.auto',backup='rb.cloud.undo';
const tasks=new Map(),encoder=new TextEncoder();
const canonical=data=>JSON.stringify(Object.fromEntries(Object.keys(data).sort().map(k=>[k,data[k]])));
const digest=async data=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',encoder.encode(canonical(data))))).join('.');
function pack(data){
 const text=JSON.stringify({format:'RejarBox',version:1,savedAt:new Date().toISOString(),data});
 if(encoder.encode(text).length>2097152)throw Error('size');
 decode(text);return text;
}
function request(op,token='',text=''){
 const id=Date.now().toString(36)+Math.random().toString(36).slice(2);
 return new Promise((ok,fail)=>{
   const timer=setTimeout(()=>{tasks.delete(id);fail(Error('io'))},45000);
   tasks.set(id,r=>{clearTimeout(timer);r.error?fail(Error(r.error)):ok(r)});
   bridge.request(id,op,token,text);
 });
}
let busy=false,remote=null,action=null;
const messages={
 changed:'Файл изменился. Проверь копию и выбери, какую версию оставить.',
 io:'Нет доступа к файлу. Проверь подключение и облачный диск. Прогресс на телефоне сохранён.',
 permission:'Нужен файл Rejar Box с постоянным доступом для чтения и записи. Попробуй другую папку или диск.',
 picker:'Android не смог открыть выбор файла.',cancel:'Выбор отменён.',
 size:'Копия больше 2 МБ.',empty:'Сначала начни игру на этом устройстве.',
 invalid:'Не удалось проверить сохранение. Автозапись приостановлена.',
 local:'Не удалось создать локальную копию. Проверь свободное место.'
};
function status(s){
 if(ui)el('cloudStatus').textContent=s;
 else if(s&&document.querySelector('a[href="transfer.html"]')){
   const link=document.querySelector('a[href="transfer.html"]');
   link.title=s;link.style.boxShadow='0 0 0 2px #ffba68';
   if(!document.getElementById('cloudNotice')){
     const a=document.createElement('a');a.id='cloudNotice';a.href='transfer.html';
     a.textContent='☁ '+s;a.style.cssText='display:block;color:#ffdc91;font-size:14px;padding:12px 0';
     document.querySelector('header')?.after(a);
   }
 }
}
function controls(){
 if(!ui)return;
 const linked=bridge.linked();
 el('connected').hidden=!linked;el('linkFile').hidden=linked;
 el('auto').checked=ls.getItem(auto)==='1';
 el('undo').hidden=!ls.getItem(backup);
 el('review').hidden=!action;
 ui.querySelectorAll('button,input').forEach(b=>b.disabled=busy||!!action&&!['yes','no'].includes(b.id));
 el('push').disabled ||= !remote;
 el('pull').disabled ||= !remote?.data;
 el('auto').disabled ||= !remote||ls.getItem(base)!==remote.token;
}
function stop(){ls.removeItem(notice);ls.removeItem(auto);ls.removeItem(base)}
async function run(fn){
 if(busy)return;
 busy=true;controls();
 try{await fn()}
 catch(e){
   if(['changed','invalid'].includes(e.message)){ls.removeItem(auto);remote=null;ls.setItem(notice,messages[e.message])}
   status(messages[e.message]||messages.invalid);
 }finally{busy=false;controls()}
}
window.rbCloudReply=(id,b64)=>{
 const result=JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(b64),c=>c.charCodeAt(0))));
 if(id==='pick'){
   if(result.error){status(messages[result.error]);controls();return}
   stop();run(()=>inspect(true));return;
 }
 const callback=tasks.get(id);tasks.delete(id);callback?.(result);
};
function summary(data){
 const lines=[];
 if(data.rb_profile)lines.push('Профиль · '+JSON.parse(data.rb_profile).name);
 if(Object.keys(data).some(k=>k.startsWith('hornet_'))){
   const count=new Set(Object.keys(data).filter(k=>/^hornet_hi_d[0-2]_m\d+$/.test(k)&&+data[k]>0).map(k=>k.split('_m')[1])).size;
   lines.push('Стальной шершень · миссий с рекордом '+count);
 }
 if(Object.keys(data).some(k=>k.startsWith('strazha_')))lines.push('Ночная стража · пройдено '+Object.keys(JSON.parse(data.strazha_prog||'{}').m||{}).length);
 if(Object.keys(data).some(k=>k.startsWith('petlya_')))lines.push('Петля прилива · этап '+(JSON.parse(data.petlya_save||'{}').st||0));
 return lines.join('\n')||describe(data);
}
async function inspect(picked=false){
 remote=null;el('remote').textContent='';
 if(!bridge.linked()){status('Облако не подключено');return}
 status('Проверяю файл…');
 const r=await request('read');
 if(!r.text&&r.fresh){
   remote={token:r.token};status('Файл создан. Сохрани в него прогресс.');
   if(picked){
     const local=current();
     if(Object.keys(local).length)await send(local,r.token);
     else {mark(r.token,await digest(local));status('Файл создан. Первая копия появится после начала игры.')}
     ls.setItem(auto,'1');
   }
   return;
 }
 let obj;try{obj=decode(r.text)}catch{throw Error('invalid')}
 remote={token:r.token,data:obj.data};
 const date=new Date(obj.savedAt);
 el('remote').textContent='В файле'+(Number.isFinite(date.getTime())?' · '+date.toLocaleString('ru-RU'):'')+'\n'+summary(obj.data);
 if(canonical(current())===canonical(obj.data)){
   mark(r.token,await digest(obj.data));status('На телефоне и в файле одинаковый прогресс.');
 }else if(ls.getItem(base)!==r.token){
   ls.removeItem(auto);status('В файле другая версия. Выбери, что сохранить.');
 }else status('На телефоне есть изменения.');
}
function mark(token,hash){ls.removeItem(notice);ls.setItem(base,token);ls.setItem('rb.cloud.local',hash)}
async function send(data,token){
 if(!Object.keys(data).length)throw Error('empty');
 const text=pack(data),hash=await digest(data);
 const result=await request('write',token,text);
 mark(result.token,hash);
 if(ui){remote={token:result.token,data};el('remote').textContent='В файле · '+new Date().toLocaleString('ru-RU')+'\n'+summary(data);status('Копия записана в выбранный файл.')}
}
function replace(data){
 const old=current();
 function apply(next){
   for(const k of Object.keys(current()))ls.removeItem(k);
   for(const [k,v] of Object.entries(next))ls.setItem(k,v);
 }
 try{ls.setItem(backup,JSON.stringify(old))}catch{throw Error('local')}
 try{apply(data)}catch{apply(old);throw Error('local')}
 window.refresh?.();el('present').textContent=summary(current());
}
function ask(question,fn){
 action=fn;el('question').textContent=question;controls();el('review').scrollIntoView({block:'center'});
}
if(ui){
 ui.hidden=false;el('present').textContent=summary(current());
 el('create').onclick=()=>{location.href='/cloud-new'};
 el('open').onclick=()=>{location.href='/cloud-open'};
 el('retry').onclick=()=>run(()=>inspect());
 el('auto').onchange=()=>{ls.setItem(auto,el('auto').checked?'1':'0');status(el('auto').checked?'Автозапись включена.':'Автозапись выключена.')};
 el('unlink').onclick=()=>run(async()=>{
   await request('disconnect');stop();remote=null;el('remote').textContent='';status('Отключено. Файл остался на диске.');
 });
 el('push').onclick=()=>{
   const save=()=>send(current(),remote.token);
   if(remote.data)ask('Заменить содержимое файла прогрессом с телефона для всех игр?',save);
   else run(save);
 };
 el('pull').onclick=()=>ask('Заменить прогресс и настройки всех игр на телефоне содержимым файла? Предыдущую версию можно вернуть.',async()=>{
   const r=await request('read');
   if(r.token!==remote.token)throw Error('changed');
   const hash=await digest(remote.data);
   stop();replace(remote.data);mark(remote.token,hash);
   status('Прогресс восстановлен. Для дальнейшей записи включи автоматическое обновление копии.');
 });
 el('undo').onclick=()=>ask('Вернуть локальные сохранения до последней замены? Автозапись отключится.',async()=>{
   const data=JSON.parse(ls.getItem(backup));
   if(Object.keys(data).length)pack(data);
   stop();replace(data);status('Локальная версия восстановлена. Файл на диске не изменён.');
 });
 el('no').onclick=()=>{action=null;controls()};
 el('yes').onclick=()=>{const fn=action;action=null;run(fn)};
 run(()=>inspect());
}else{
 // Poll only for changes to local progress. Do not fetch a file on every game frame.
 async function check(){
   if(ls.getItem(auto)!=='1'||!ls.getItem(base)||!bridge.linked())return;
   const data=current(),token=ls.getItem(base);
   if(!Object.keys(data).length)return;
   if(await digest(data)!==ls.getItem('rb.cloud.local')){
     if(ls.getItem(auto)==='1'&&ls.getItem(base)===token)await send(data,token);
   }
   else if(!window.rbGame&&(await request('read')).token!==token)throw Error('changed');
 }
 const tick=()=>run(check);
 if(bridge.linked()){
   if(ls.getItem(notice))status(ls.getItem(notice));
   tick();
   if(window.rbGame)setInterval(()=>{if(!document.hidden)tick()},15000);
   document.addEventListener('visibilitychange',tick);
   addEventListener('pageshow',e=>{if(e.persisted)tick()});
 }
}
})();

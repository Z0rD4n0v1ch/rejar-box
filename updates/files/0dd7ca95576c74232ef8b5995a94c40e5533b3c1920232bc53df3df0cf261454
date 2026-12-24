window.makeProfile=({el,store,icon,esc,blip})=>{
 const levels=[0,100,250,450,700,1000,1350,1800,2300,2960];
 const titles=['Новичок','Искатель','Разведчик','Следопыт','Пилот','Ветеран','Хранитель','Мастер','Чемпион','Легенда RB'];
 const heroes=['Илья','Ник','Варвара','Марта','Митрич','Кеа','Семён','Олаф','Рыков','Ато'];
 const bounds=[11,76,15,3];
 const fields=['air','island','city','ends'];
 const games=['Стальной шершень','Петля прилива','Ночная стража'];
 const root=el('profile');
 let record,level,xp,won,chosen,name;
 function best(values){
   const prev=store.get('rb_record',{})||{};
   record=values.map((n,i)=>Math.min(bounds[i],Math.max(0,Number.isInteger(n)?n:0,Number.isInteger(prev[fields[i]])?prev[fields[i]]:0)));
   if(record.some((n,i)=>n>(prev[fields[i]]||0)))
     store.set('rb_record',Object.fromEntries(fields.map((f,i)=>[f,record[i]])));
   return record;
 }
 function update(rows){
   won=rows.filter(r=>r[2]>=r[3]).length;
   xp=50*(record[0]+record[2])+10*record[1]+100*won;
   level=levels.filter(t=>t<=xp).length;
   const player=store.get('rb_profile',{})||{};
   name=typeof player.name==='string'?player.name.slice(0,20):'Игрок';
   chosen=Number.isInteger(player.avatar)&&player.avatar>=0&&player.avatar<level?player.avatar:0;
   el('profileBtn').style.setProperty('--player-pos',chosen*100/9+'%');
   el('profileBtn').title='Уровень '+level+' · '+titles[level-1];
   if(!root.hidden)draw();
 }
 function save(n,i){
   try{localStorage.setItem('rb_profile',JSON.stringify({name:n,avatar:i,st:Date.now()}))}
   catch{el('profileNote').textContent='Не удалось сохранить профиль.';return}
   chosen=i;name=n;blip();draw();
 }
 function face(i){return '<span class="pf-face" style="background-position:'+i*100/9+'% center"></span>'}
 function activity(){
   const {games:rows,recent}=window.readActivity();
   const total=rows.reduce((n,g)=>n+g.ms,0),runs=rows.reduce((n,g)=>n+g.runs,0);
   const max=Math.max(...rows.map(g=>g.ms));
   const best=rows.findIndex(g=>g.ms===max);
   const favorite=max&&rows.filter(g=>g.ms===max).length===1?games[best]:'—';
   function duration(ms){
     const m=Math.floor(ms/60000),s=Math.floor(ms/1000)%60;
     return m>=60?Math.floor(m/60)+' ч '+m%60+' мин':m?m+' мин '+s+' с':ms&&s===0?'<1 с':s+' с';
   }
   const date=new Intl.DateTimeFormat('ru-RU',{day:'2-digit',month:'short',hour:'2-digit',minute:'2-digit'});
   return `<section class="activity">
    <div class="sectionTitle"><h2>Статистика</h2><span>На устройстве</span></div>
    <div class="activity-box">
      <div class="activity-total"><div>Время в играх<b>${duration(total)}</b></div><div>Запуски<b>${runs}</b></div></div>
      <p>Любимая игра <strong>${favorite}</strong></p>
      ${rows.map((g,i)=>`<div class="activity-row"><span>${games[i]}</span><small>× ${g.runs}</small><b>${duration(g.ms)}</b></div>
       <div class="activity-track"><i style="width:${total?g.ms/total*100:0}%;background:${['#ffb94e','#55dcd3','#9bb1ff'][i]}"></i></div>`).join('')}
      <details><summary>Последние сессии (${recent.length})</summary>
      ${recent.map(s=>`<div class="activity-row"><span>${games[s.game]}<small>${date.format(s.at)}</small></span><b>${duration(s.ms)}</b></div>`).join('')||'Запусти игру, чтобы начать отсчёт.'}
      <p>Учитывается время в открытой игре вместе с меню. Любимая игра определяется по времени. История хранит до 10 сессий на этом устройстве.</p></details>
    </div></section>`;
 }
 function draw(){
   const next=levels[level],from=levels[level-1],pct=next?100*(xp-from)/(next-from):100;
   root.innerHTML=`
    <div class="pf-hero">
      <div class="pf-identity">
        <div class="pf-avatar">${face(chosen)}</div>
        <div class="pf-who"><small>УРОВЕНЬ ${String(level).padStart(2,'0')}</small>
          <button id="rename" aria-label="Изменить имя игрока"><b>${esc(name)}</b>${icon('pencil')}</button>
          <span>${titles[level-1]}</span>
        </div>
      </div>
      <div class="pf-xp"><strong>${xp} XP</strong><span>${next?'До уровня '+(level+1)+' · '+(next-xp)+' XP':'Максимальный уровень'}</span></div>
      <div class="pf-meter"><i style="width:${pct}%"></i></div>
    </div>
    ${activity()}
    <div class="pf-body">
      <div><div class="sectionTitle"><h2>Аватары</h2><span>${level} / 10</span></div>
        <div class="pf-grid">${heroes.map((h,i)=>`<button data-face="${i}" aria-label="${h}, уровень ${i+1}" aria-pressed="${i===chosen}" class="${i>=level?'pf-locked':''}">${face(i)}${i>=level?'<span>'+icon('lock')+(i+1)+'</span>':i===chosen?'<b>✓</b>':''}</button>`).join('')}</div>
        <p id="profileNote" role="status">${next?'Следующая награда — '+heroes[level]+' на '+(level+1)+'-м уровне.':'Коллекция аватаров собрана.'}</p>
      </div>
      <div><div class="sectionTitle"><h2>Лучшие результаты</h2></div>
        <div class="pf-stats">${[...games,'Достижения'].map((title,i)=>{
           const n=i===3?won:record[i],total=i===3?9:bounds[i];
           return `<div><span>${title}</span><b>${n} / ${total}</b><strong>+${n*[50,10,50,100][i]} XP</strong></div>`;
        }).join('')}</div>
        <details><summary>Как получить опыт?</summary>За каждую пройденную миссию — 50 XP, за этап «Петли прилива» — 10 XP, за достижение библиотеки — 100 XP. Учитывается лучший результат. Повторное прохождение не даёт дополнительного опыта.</details>
      </div>
    </div>`;
   el('rename').onclick=()=>{el('playerName').value=name;el('nameBox').showModal();el('playerName').select()};
   root.querySelectorAll('[data-face]').forEach(btn=>btn.onclick=()=>{
     const i=+btn.dataset.face;
     if(i>=level){el('profileNote').textContent=heroes[i]+' · уровень '+(i+1)+' · нужно ещё '+(levels[i]-xp)+' XP';return}
     save(name,i);el('profileNote').textContent='Выбран аватар · '+heroes[i];
   });
 }
 el('nameForm').onsubmit=e=>{
   e.preventDefault();
   const n=el('playerName').value.trim();
   if(!n)return;
   el('nameBox').close();save(n,chosen);
 };
 el('cancelName').onclick=()=>el('nameBox').close();
 return {best,update};
};

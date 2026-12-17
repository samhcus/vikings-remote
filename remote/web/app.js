'use strict';
const $=id=>document.getElementById(id);
let paired=false, reachable=false, busy=false, checking=false, holdTimer, held=false, cooldown=0;
let pairingOpen=false, features=null, serverOffset=0, selectedTab='remote', mutationVersion=0;
let gesture=null, expiredTimerChecked=0, refreshTimer, timerSelection=null;
let mode='buttons', requestTail=Promise.resolve();
try{if(localStorage.getItem('vikings-navigation')==='touchpad')mode='touchpad';}catch{}
const controlButtons=()=>document.querySelectorAll('#controls button,#controls input,#evening button,#evening input');
function message(text=''){$('message').textContent=text;}
function canAct(){return paired&&reachable&&!busy;}
function countdown(){
  if(!features||!features.sleepAt)return '';
  const seconds=Math.max(0,Math.ceil((features.sleepAt-(Date.now()+serverOffset))/1000));
  if(!seconds)return reachable?'Checking timer…':'Timer ended · status unavailable';
  return Math.floor(seconds/60)+':'+String(seconds%60).padStart(2,'0');
}
function renderTimer(){
  const active=!!(features&&features.sleepAt);
  $('timer-active').hidden=!active;$('timer-idle').hidden=active;
  if(active)$('timer-reading').textContent=countdown();
  document.querySelectorAll('[data-minutes]').forEach(b=>b.setAttribute('aria-pressed',String(!!(active&&timerSelection&&timerSelection.deadline===features.sleepAt&&timerSelection.minutes===Number(b.dataset.minutes)))));
  const parts=[];
  if(features&&features.night)parts.push('Quiet mode');
  if(active){const value=countdown();parts.push(/^\d/.test(value)?'Sleep in '+value:value);}
  if(parts.length&&!reachable)parts.push('Last checked');
  $('active-summary').textContent=parts.join(' · ');
  $('active-summary').hidden=!paired||!parts.length;
  $('active-summary').classList.toggle('stale',!reachable);
  if(active&&reachable&&features.sleepAt<=Date.now()+serverOffset&&expiredTimerChecked!==features.sleepAt&&!busy&&!checking){
    expiredTimerChecked=features.sleepAt;check(true);
  }
}
function applyFeatures(raw){
  if(!raw||raw.ambientSupported!==true){features=null;return;}
  const number=(value,min,max)=>typeof value==='number'&&Number.isFinite(value)&&value>=min&&value<=max?value:null;
  const now=number(raw.serverNow,1,Number.MAX_SAFE_INTEGER);
  if(now!==null)serverOffset=now-Date.now();
  const sleepAt=number(raw.sleepAt,0,Number.MAX_SAFE_INTEGER);
  features={
    ambientSupported:true,night:raw.night===true,
    nightRestoreVolume:number(raw.nightRestoreVolume,0,100),
    volume:number(raw.volume,0,100),muted:raw.muted===true,
    sleepAt:sleepAt===null?0:sleepAt,ambient:raw.ambient===true,
    youtube:raw.youtube===true,awake:raw.awake!==false,
  };
}
function renderPanels(){
  $('controls').hidden=!paired||selectedTab!=='remote';
  $('evening').hidden=!paired||selectedTab!=='evening';
  for(const name of ['remote','evening']){
    const selected=selectedTab===name;$('tab-'+name).setAttribute('aria-selected',String(selected));$('tab-'+name).tabIndex=selected?0:-1;
  }
}
function switchTab(tab,focus=false){
  selectedTab=tab==='evening'&&features?'evening':'remote';renderPanels();
  held=false;stopHold();cancelGesture();
  if(focus)$(selectedTab==='remote'?'remote-title':'evening-title').focus({preventScroll:true});
}
function renderFeatures(){
  const supported=!!features;
  $('view-tabs').hidden=!paired||!supported;
  if(!supported&&selectedTab==='evening')selectedTab='remote';
  renderPanels();
  if(!supported){renderTimer();return;}
  $('ambient-toggle').textContent=features.ambient?'Return to TV':'Show ambience ↗';
  $('ambient-toggle').setAttribute('aria-pressed',String(features.ambient));
  $('night-toggle').setAttribute('aria-pressed',String(features.night));
  $('night-toggle').textContent=features.night?'Restore previous volume':'Enable quiet mode';
  const volume=features.volume===null?'Volume unavailable':(features.muted?'Muted · ':'Volume ')+Math.round(features.volume)+'%';
  $('volume-reading').textContent=reachable?volume:'Last checked: '+volume;
  $('volume-reading').classList.toggle('stale-reading',!reachable);
  $('quiet-detail').textContent=features.night&&features.nightRestoreVolume!==null
    ?'Turning quiet mode off restores '+Math.round(features.nightRestoreVolume)+'% volume.'
    :'Caps volume at 12% without raising an already quiet TV.';
  $('youtube-section').hidden=!features.youtube;
  $('wake-section').hidden=features.awake;
  renderTimer();
}
function state(){
  $('status-text').textContent=reachable?(paired?'Paired · TV reachable':'Ready to pair'):'TV isn’t reachable';
  $('status').classList.toggle('ready',reachable&&paired);
  $('pairing').hidden=paired;
  controlButtons().forEach(b=>b.disabled=!reachable||!paired||busy||b.classList.contains('operation-pending'));
  $('show-code').disabled=!reachable||cooldown>0||busy;
  $('pair-form').querySelector('button').disabled=!reachable||cooldown>0||busy;
  $('reconnect').hidden=reachable;
  $('touchpad').setAttribute('aria-disabled',String(!reachable||!paired||busy));
  $('controls').setAttribute('aria-busy',String(busy));
  if(!reachable){held=false;stopHold();cancelGesture();}
  renderFeatures();
}
function stopHold(){clearTimeout(holdTimer);holdTimer=null;}
function cancelGesture(){gesture=null;$('touchpad').classList.remove('active');}
function api(route,data={}){
  const next=requestTail.then(()=>performRequest(route,data));
  requestTail=next.catch(()=>{});
  return next;
}
async function performRequest(route,data){
  const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),10000);
  try{
    const response=await fetch('/api/'+route,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data),credentials:'same-origin',redirect:'error',signal:controller.signal});
    let result;try{result=await response.json();}catch{throw new Error('The TV returned an unreadable response. Try again.');}
    if(!response.ok){
      if(response.status===401){paired=false;pairingOpen=false;$('pair-form').hidden=true;features=null;state();}
      if(response.status===429)startCooldown(Number(response.headers.get('Retry-After'))||300);
      if(response.status===503){reachable=false;state();}
      throw new Error(result.error||'The TV could not complete that action.');
    }
    return result;
  }catch(e){if(e.name==='AbortError'||e instanceof TypeError){reachable=false;state();throw new Error('TV isn’t reachable. Check that your iPhone and TV are on the same Wi-Fi.');}throw e;}
  finally{clearTimeout(timer);}
}
function startCooldown(seconds){
  if(cooldown)return;
  cooldown=Math.min(300,Math.max(1,seconds));state();
  const tick=setInterval(()=>{cooldown--;message('Pairing paused. Try again in '+cooldown+' seconds.');state();if(cooldown<=0){clearInterval(tick);message('You can try pairing again.');}},1000);
}
async function check(silent=false){
  if(checking||busy||document.hidden)return;
  checking=true;const version=mutationVersion;
  if(!silent)$('status-text').textContent='Checking TV…';
  try{
    const s=await api('status');
    if(version!==mutationVersion||busy)return;
    paired=s.paired===true;reachable=s.reachable===true;applyFeatures(s.features);state();
    if(!silent){if(!reachable)message('Turn on the TV. If it’s asleep off Wi-Fi, use its physical remote.');else message();}
  }catch(e){if(version===mutationVersion){state();message(e.message);}}
  finally{checking=false;}
}
async function command(route,data,button,successMessage=''){
  if(!canAct())return false;
  busy=true;mutationVersion++;
  if(button){button.classList.add('operation-pending');button.disabled=true;}
  state();
  try{
    const result=await api(route,data);
    if(Object.prototype.hasOwnProperty.call(result,'features'))applyFeatures(result.features);
    message(successMessage);
    if(button){button.classList.add('pressed');setTimeout(()=>button.classList.remove('pressed'),130);}
    return true;
  }catch(e){held=false;stopHold();cancelGesture();message(e.message);return false;}
  finally{
    busy=false;if(button)button.classList.remove('operation-pending');state();
    if((route==='key'&&['volume_up','volume_down','mute'].includes(data.key))||['ambient','app','wake'].includes(route)){
      clearTimeout(refreshTimer);refreshTimer=setTimeout(()=>check(true),route==='wake'?900:250);
    }
  }
}
async function press(button){
  if(button.disabled)return;
  if(button.dataset.key)await command('key',{key:button.dataset.key},button);
  else if(button.dataset.app)await command('app',{app:button.dataset.app},button);
  else await command('media',{action:button.dataset.media,...(button.dataset.direction?{direction:button.dataset.direction}:{})},button);
}
document.querySelectorAll('[data-key],[data-app],[data-media]').forEach(button=>{
  let pointerAction=false;
  button.addEventListener('pointerdown',e=>{
    if(!button.hasAttribute('data-repeat')||button.disabled)return;
    e.preventDefault();pointerAction=true;held=true;button.setPointerCapture(e.pointerId);press(button);
    const repeat=()=>{if(!held)return;press(button);holdTimer=setTimeout(repeat,160);};holdTimer=setTimeout(repeat,380);
  });
  for(const event of ['pointerup','pointercancel','lostpointercapture'])button.addEventListener(event,()=>{held=false;stopHold();});
  button.addEventListener('click',e=>{if(pointerAction&&e.detail!==0){pointerAction=false;return;}pointerAction=false;press(button);});
});
function navigationMode(next){
  mode=next==='touchpad'?'touchpad':'buttons';
  try{localStorage.setItem('vikings-navigation',mode);}catch{}
  document.querySelector('.dpad').hidden=mode!=='buttons';$('touchpad').hidden=mode!=='touchpad';
  $('mode-buttons').setAttribute('aria-pressed',String(mode==='buttons'));
  $('mode-touchpad').setAttribute('aria-pressed',String(mode==='touchpad'));
  held=false;stopHold();cancelGesture();
}
$('mode-buttons').addEventListener('click',()=>navigationMode('buttons'));
$('mode-touchpad').addEventListener('click',()=>navigationMode('touchpad'));
const pad=$('touchpad');
pad.addEventListener('pointerdown',e=>{
  if(!canAct()||e.isPrimary===false)return;
  e.preventDefault();gesture={id:e.pointerId,x:e.clientX,y:e.clientY,time:Date.now()};pad.setPointerCapture(e.pointerId);pad.classList.add('active');
});
pad.addEventListener('pointerup',e=>{
  if(!gesture||gesture.id!==e.pointerId)return;
  const start=gesture;cancelGesture();if(!canAct())return;
  const dx=e.clientX-start.x,dy=e.clientY-start.y,travel=Math.max(Math.abs(dx),Math.abs(dy));
  let key;if(travel>=28)key=Math.abs(dx)>=Math.abs(dy)?(dx>0?'dpad_right':'dpad_left'):(dy>0?'dpad_down':'dpad_up');
  else if(travel<10&&Date.now()-start.time<550)key='select';
  if(key)command('key',{key});
});
for(const event of ['pointercancel','lostpointercapture'])pad.addEventListener(event,cancelGesture);
pad.addEventListener('keydown',e=>{
  const key={ArrowUp:'dpad_up',ArrowDown:'dpad_down',ArrowLeft:'dpad_left',ArrowRight:'dpad_right',Enter:'select',' ':'select'}[e.key];
  if(key){e.preventDefault();if(!e.repeat)command('key',{key});}
});
for(const tab of ['remote','evening']){
  $('tab-'+tab).addEventListener('click',()=>switchTab(tab,true));
  $('tab-'+tab).addEventListener('keydown',e=>{if(['ArrowLeft','ArrowRight','Home','End'].includes(e.key)){e.preventDefault();const target=e.key==='Home'?'remote':e.key==='End'?'evening':tab==='remote'?'evening':'remote';switchTab(target);$('tab-'+target).focus();}});
}
$('ambient-toggle').addEventListener('click',()=>command('ambient',{enabled:!features.ambient,motion:!window.matchMedia('(prefers-reduced-motion: reduce)').matches},$('ambient-toggle')));
$('night-toggle').addEventListener('click',()=>command('night',{enabled:!features.night},$('night-toggle')));
document.querySelectorAll('[data-minutes]').forEach(button=>button.addEventListener('click',async()=>{
  const ok=await command('timer',{minutes:Number(button.dataset.minutes)},button,'Sleep timer set.');
  if(ok&&features){timerSelection={minutes:Number(button.dataset.minutes),deadline:features.sleepAt};renderTimer();}
}));
$('timer-cancel').addEventListener('click',async()=>{
  if(await command('timer',{minutes:0},$('timer-cancel'),'Sleep timer cancelled.'))document.querySelectorAll('[data-minutes]').forEach(b=>b.setAttribute('aria-pressed','false'));
});
function youtubeLink(text){
  try{
    const url=new URL(text.trim());if(url.protocol!=='https:'||url.username||url.password||url.port)return false;
    let id;if(url.hostname==='youtu.be')id=url.pathname.slice(1).split('/')[0];
    else if(['youtube.com','www.youtube.com','m.youtube.com'].includes(url.hostname)){
      id=url.pathname==='/watch'?url.searchParams.get('v'):url.pathname.match(/^\/(?:shorts|embed|live)\/([^/]+)/)?.[1];
    }
    return typeof id==='string'&&/^[A-Za-z0-9_-]{11}$/.test(id);
  }catch{return false;}
}
$('youtube-form').addEventListener('submit',async e=>{
  e.preventDefault();const input=$('youtube-url'),url=input.value.trim();
  if(!youtubeLink(url)){$('youtube-error').textContent='Paste a valid HTTPS YouTube video link.';input.setAttribute('aria-invalid','true');input.focus();return;}
  $('youtube-error').textContent='';input.removeAttribute('aria-invalid');
  const ok=await command('youtube',{url},$('youtube-form').querySelector('button'),'Opened in YouTube on the TV.');
  if(!ok)$('youtube-error').textContent=$('message').textContent;
});
$('youtube-url').addEventListener('input',()=>{$('youtube-error').textContent='';$('youtube-url').removeAttribute('aria-invalid');});
$('wake-tv').addEventListener('click',()=>command('wake',{},$('wake-tv'),'Wake request sent to the TV.'));
document.addEventListener('visibilitychange',()=>{held=false;stopHold();cancelGesture();if(!document.hidden)check(true);});
window.addEventListener('blur',()=>{held=false;stopHold();cancelGesture();});
$('show-code').addEventListener('click',async()=>{
  if(cooldown||busy)return;busy=true;mutationVersion++;state();
  try{await api('pair/start');pairingOpen=true;$('pair-form').hidden=false;message('Enter the four digits shown on the TV.');$('pin').focus();}
  catch(e){message(e.message);}finally{busy=false;state();}
});
$('pair-form').addEventListener('submit',async e=>{
  e.preventDefault();if(cooldown||!pairingOpen||busy)return;const pin=$('pin').value.trim();if(!/^\d{4}$/.test(pin)){message('Enter the four-digit TV code.');return;}
  busy=true;mutationVersion++;state();
  try{await api('pair/verify',{pin});$('pin').value='';busy=false;await check();if(paired&&reachable)(mode==='touchpad'?pad:document.querySelector('.ok')).focus({preventScroll:true});}
  catch(error){message(error.message);$('pin').select();}finally{busy=false;state();}
});
$('reconnect').addEventListener('click',()=>check());
$('connection-toggle').addEventListener('click',()=>{const open=$('connection-panel').hidden;$('connection-panel').hidden=!open;$('connection-toggle').setAttribute('aria-expanded',String(open));});
$('keyboard-toggle').addEventListener('click',()=>{const open=$('typing').hidden;$('typing').hidden=!open;$('keyboard-toggle').setAttribute('aria-expanded',String(open));if(open)$('text').focus();});
$('typing').addEventListener('submit',async e=>{e.preventDefault();await command('text',{text:$('text').value},$('typing').querySelector('button'),'Text sent to the TV.');});
$('forget').addEventListener('click',async()=>{
  if(busy)return;busy=true;mutationVersion++;state();
  try{await api('forget');paired=false;features=null;pairingOpen=false;$('pair-form').hidden=true;state();message('This phone is no longer paired.');}
  catch(e){message(e.message);}finally{busy=false;state();}
});
navigationMode(mode);check();
setInterval(()=>{if(!document.hidden)renderTimer();},1000);
setInterval(()=>{if(!document.hidden)check(true);},15000);

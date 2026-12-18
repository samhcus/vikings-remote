'use strict';
const $=id=>document.getElementById(id);
let paired=false, reachable=false, busy=false, checking=false, holdTimer, held=false, cooldown=0;
let pairingOpen=false, features=null, serverOffset=0, mutationVersion=0;
let gesture=null, expiredTimerChecked=0, refreshTimer, timerSelection=null;
let mode='touchpad', requestTail=Promise.resolve(), keyboardPreference=null;
try{const saved=localStorage.getItem('raven-keyboard-target');if(saved==='youtube'||saved==='tv')keyboardPreference=saved;}catch{}
let rapidQueue=[], rapidRunning=false, rapidBusy=false, viewportFrame=0;
let photoBlob=null, photoURL=null, photoGeneration=0, photoPreparing=false, photoUploading=false;
let powerPending=null, appsList=[], appsLoaded=false, appsLoading=false, appsFailure='', appActing=false;
let settingsOpen=false, editing=false;
let channelList=[], channelsLoading=false, channelTuning=false, channelFailure='', nowPlaying=null;
const defaultGroupOrder=['navigation','playback','volume'];
let groupOrder=[...defaultGroupOrder];
const validOrder=saved=>saved&&Array.isArray(saved.order)&&saved.order.length===3&&new Set(saved.order).size===3&&saved.order.every(id=>defaultGroupOrder.includes(id));
try{
  const saved=JSON.parse(localStorage.getItem('raven-layout-v3'));
  if(saved?.version===3&&validOrder(saved))groupOrder=saved.order;
  else localStorage.setItem('raven-layout-v3',JSON.stringify({version:3,order:groupOrder}));
}catch{}
const rapidKeys=new Set(['dpad_up','dpad_down','dpad_left','dpad_right','select','back','menu']);
function isRapid(route,data){return route==='key'||route==='media';}
function isRapidButton(button){return !!button.dataset.key||!!button.dataset.media;}
try{const savedMode=localStorage.getItem('vikings-navigation');if(savedMode==='buttons'||savedMode==='touchpad')mode=savedMode;}catch{}
const controlButtons=()=>document.querySelectorAll('#controls .group-content button,#controls .group-content input,#evening button,#evening input');
function message(text=''){$('message').textContent=text;}
function canAct(){return paired&&reachable&&!busy&&!editing;}
function canNavigate(){return paired&&reachable&&!editing;}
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
  if(features&&features.night)parts.push('Quiet');
  if(active){const value=countdown();parts.push(/^\d/.test(value)?'Sleep in '+value:value);}
  if(parts.length&&!reachable)parts.push('Last checked');
  $('active-summary').textContent=parts.join(' · ');
  $('active-summary').hidden=!paired||!parts.length||settingsOpen;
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
    awake:typeof raw.awake==='boolean'?raw.awake:null,power:raw.power===true&&typeof raw.awake==='boolean',apps:raw.apps===true,channels:raw.channels===true,youtube:raw.youtube===true,
    background:raw.background&&raw.background.supported===true?{supported:true,canChange:raw.background.canChange===true,mode:raw.background.mode==='photo'?'photo':'motion',revision:typeof raw.background.revision==='string'?raw.background.revision:'',motionAvailable:raw.background.motionAvailable===true,reason:typeof raw.background.reason==='string'?raw.background.reason:''}:null,
  };
}
function renderPanels(){
  $('controls').hidden=!paired||settingsOpen;
  $('evening').hidden=!paired||!features;
  $('settings').hidden=!settingsOpen;
  $('settings-open').setAttribute('aria-expanded',String(settingsOpen));
  $('settings-open').setAttribute('aria-label',settingsOpen?'Close settings':'Settings');
  $('settings-open').title=settingsOpen?'Back to remote':'Settings';
}
function switchTab(tab,focus=false){
  endEdit();clearRapid();held=false;stopHold();cancelGesture();
  $('typing').hidden=true;$('keyboard-toggle').setAttribute('aria-expanded','false');
  settingsOpen=tab==='settings';state();
  window.scrollTo(0,0);
  if(focus)$(settingsOpen?'settings-title':'remote-title').focus({preventScroll:true});
}
function renderFeatures(){
  const supported=!!features;
  $('edit-layout').disabled=!paired||!reachable;
  $('power-tv').hidden=!paired||!features?.power;
  $('power-tv').disabled=!paired||!reachable||editing||powerPending!==null;
  $('power-tv').setAttribute('aria-label',powerPending===null?(features?.awake?'Sleep TV':'Wake TV'):(powerPending?'Waking TV':'Sleeping TV'));
  $('power-tv').setAttribute('aria-busy',String(powerPending!==null));

  renderPanels();
  renderBackground();renderChannels();renderTypingTarget();
  $('remote-volume').textContent=!supported||features.volume===null?'Volume':(features.muted?'Muted':Math.round(features.volume)+'%');
  $('remote-volume').classList.toggle('stale-reading',!reachable);
  const mute=document.querySelector('[data-key="mute"]'),muted=features?.muted===true;
  mute.setAttribute('aria-pressed',String(muted));mute.setAttribute('aria-label',muted?'Unmute':'Mute');mute.title=muted?'Unmute':'Mute';mute.querySelector('use').setAttribute('href',muted?'#mute':'#volume');
  if(!supported){renderTimer();return;}
  $('ambient-toggle').textContent=features.ambient?'Close':'Show';
  $('ambient-toggle').setAttribute('aria-pressed',String(features.ambient));
  $('night-toggle').setAttribute('aria-pressed',String(features.night));
  $('night-toggle').textContent=features.night?'On':'Off';
  const volume=features.volume===null?'Volume unavailable':(features.muted?'Muted · ':'Volume ')+Math.round(features.volume)+'%';
  const restore=features.night&&features.nightRestoreVolume!==null?' · Restore '+Math.round(features.nightRestoreVolume)+'%':'';
  $('volume-reading').textContent=(reachable?volume:'Last checked: '+volume)+restore;
  $('volume-reading').classList.toggle('stale-reading',!reachable);
  $('quiet-detail').textContent=features.night&&features.nightRestoreVolume!==null
    ?'Turning quiet mode off restores '+Math.round(features.nightRestoreVolume)+'% volume.'
    :'Caps volume at 12% without raising an already quiet TV.';

  renderTimer();
}
function state(){
  $('status-text').textContent=reachable?(paired?(features?.awake===false?'Standby':'Connected'):'Pair TV'):'TV offline';
  if(powerPending!==null)$('status-text').textContent=powerPending?'Waking…':'Sleeping…';
  $('status').classList.toggle('ready',reachable&&paired);
  $('pairing').hidden=paired||settingsOpen;
  controlButtons().forEach(b=>{
    const allowedRapid=isRapidButton(b)&&(rapidBusy||(!busy&&rapidRunning));
    b.disabled=editing||!reachable||!paired||(!b.closest('#controls')&&(((busy||rapidRunning)&&!allowedRapid)||(b.classList.contains('operation-pending')&&!allowedRapid)));
  });
  $('show-code').disabled=!reachable||cooldown>0||busy;
  $('pair-form').querySelector('button').disabled=!reachable||cooldown>0||busy;
  $('reconnect').hidden=reachable;
  $('touchpad').setAttribute('aria-disabled',String(!canNavigate()));
  $('touchpad').tabIndex=paired&&reachable&&!editing?0:-1;
  $('controls').setAttribute('aria-busy',String(busy));
  $('evening').setAttribute('aria-busy',String(busy));
  if(!reachable||!paired){endEdit();held=false;stopHold();cancelGesture();clearRapid();clearFeedback();}
  $('offline-actions').hidden=reachable||settingsOpen;
  renderFeatures();
  $('apps-toggle').disabled=!paired;
  renderAppsState();scheduleViewport();
  if(!busy&&!rapidRunning&&rapidQueue.length)Promise.resolve().then(drainRapid);
}
function stopHold(){clearTimeout(holdTimer);holdTimer=null;}
function clearFeedback(){document.querySelectorAll('button.pressed').forEach(button=>button.classList.remove('pressed'));}
function cancelGesture(){gesture=null;$('touchpad').classList.remove('active');}
function api(route,data={}){
  const next=requestTail.then(()=>performRequest(route,data));
  requestTail=next.catch(()=>{});
  return next;
}
async function performRequest(route,data){
  // The dispatch guard also covers requests queued before editing began.
  if(editing&&route!=='status')throw new Error('Finish arranging controls before using the TV.');
  const photo=route==='background/photo';
  const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),photo?30000:route==='channels'?20000:10000);
  try{
    const response=await fetch('/api/'+route,{method:'POST',headers:{'Content-Type':photo?'image/jpeg':'application/json'},body:photo?data:JSON.stringify(data),credentials:'same-origin',redirect:'error',signal:controller.signal});
    let result;try{result=await response.json();}catch{throw new Error('The TV returned an unreadable response. Try again.');}
    if(!response.ok){
      if(response.status===401){paired=false;pairingOpen=false;$('pair-form').hidden=true;features=null;nowPlaying=null;channelList=[];closeChannels();clearPhoto();appsList=[];appsLoaded=false;closeApps();state();}
      if(response.status===429)startCooldown(Number(response.headers.get('Retry-After'))||300);
      if(response.status===503&&!['channels','channel'].includes(route)){reachable=false;state();}
      const error=new Error(result.error||'The TV could not complete that action.');error.status=response.status;throw error;
    }
    return result;
  }catch(e){if(e.name==='AbortError'||e instanceof TypeError){if(!['channels','channel'].includes(route)){reachable=false;state();}throw new Error(photo?'Upload status unknown. Reconnect to check the TV before trying again.':'TV isn’t reachable. Check that your iPhone and TV are on the same Wi-Fi.');}throw e;}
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
  busy=true;rapidBusy=isRapid(route,data);mutationVersion++;
  if(button){button.classList.add('operation-pending');if(!rapidBusy&&!button.closest('#controls'))button.disabled=true;}
  state();
  try{
    const result=await api(route,data);
    if(route==='power'&&(result.features?.power!==true||result.features?.awake!==data.awake))throw new Error('The TV did not confirm its power state.');
    if(route.startsWith('background/')&&result.features?.background?.supported!==true)throw new Error('Background not confirmed. Reconnect to check the TV.');
    if(Object.prototype.hasOwnProperty.call(result,'features'))applyFeatures(result.features);
    message(successMessage);
    return true;
  }catch(e){held=false;stopHold();cancelGesture();clearRapid();clearFeedback();message(e.message);return false;}
  finally{
    busy=false;rapidBusy=false;if(button)button.classList.remove('operation-pending');state();
    if((route==='key'&&['volume_up','volume_down','mute','sleep'].includes(data.key))||['ambient','app','wake'].includes(route)){
      clearTimeout(refreshTimer);refreshTimer=setTimeout(()=>check(true),route==='wake'?900:250);
    }
  }
}
function clearRapid(){
  const pending=rapidQueue;rapidQueue=[];pending.forEach(item=>item.resolve(false));
}
function queueRapid(route,data,button,successMessage=''){
  if(editing||!paired||!reachable||document.hidden)return Promise.resolve(false);
  if(rapidQueue.length>=8){message('TV is catching up. Wait a moment.');return Promise.resolve(false);}
  return new Promise(resolve=>{rapidQueue.push({route,data,button,successMessage,resolve});drainRapid();});
}
async function drainRapid(){
  if(rapidRunning||busy)return;
  rapidRunning=true;
  try{
    while(rapidQueue.length&&!busy){
      const next=rapidQueue.shift();
      if(editing||!paired||!reachable||document.hidden){next.resolve(false);clearRapid();break;}
      const ok=await command(next.route,next.data,next.button,next.successMessage);next.resolve(ok);
      if(!ok){clearRapid();break;}
    }
  }finally{rapidRunning=false;state();}
}
async function press(button){
  if(editing||button.disabled)return;
  const route=button.dataset.key?'key':button.dataset.app?'app':'media';
  const data=button.dataset.key?{key:button.dataset.key}:button.dataset.app?{app:button.dataset.app}:{action:button.dataset.media,...(button.dataset.direction?{direction:button.dataset.direction}:{})};
  if(isRapid(route,data))await queueRapid(route,data,button);
  else {const ok=await command(route,data,button);if(ok&&button.closest('#apps-sheet'))closeApps();}
}
// A double-click default must not magnify controls. Clicks still dispatch separately.
// No touchend cancellation: that would suppress Safari's intentional synthetic clicks.
document.addEventListener('dblclick',event=>{
  if(event.target.closest&&event.target.closest('button,#touchpad'))event.preventDefault();
},{passive:false});
document.querySelectorAll('[data-key],[data-app],[data-media]').forEach(button=>{
  button.addEventListener('pointerdown',()=>{if(!button.disabled)button.classList.add('pressed');});
  for(const event of ['pointerup','pointercancel','lostpointercapture','blur'])button.addEventListener(event,()=>button.classList.remove('pressed'));
  button.addEventListener('keydown',event=>{if(!button.disabled&&['Enter',' '].includes(event.key))button.classList.add('pressed');});
  button.addEventListener('keyup',()=>button.classList.remove('pressed'));
  let pointerAction=false;
  button.addEventListener('pointerdown',e=>{
    if(!button.hasAttribute('data-repeat')||button.disabled)return;
    e.preventDefault();pointerAction=true;held=true;button.setPointerCapture(e.pointerId);press(button);
    const repeat=()=>{if(!held)return;if(!busy&&!rapidRunning)press(button);holdTimer=setTimeout(repeat,160);};holdTimer=setTimeout(repeat,380);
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
  if(!canNavigate()||e.isPrimary===false)return;
  e.preventDefault();gesture={id:e.pointerId,x:e.clientX,y:e.clientY,time:Date.now()};pad.setPointerCapture(e.pointerId);pad.classList.add('active');
});
pad.addEventListener('pointerup',e=>{
  if(!gesture||gesture.id!==e.pointerId)return;
  const start=gesture;cancelGesture();if(!canNavigate())return;
  const dx=e.clientX-start.x,dy=e.clientY-start.y,travel=Math.max(Math.abs(dx),Math.abs(dy));
  let key;if(travel>=28)key=Math.abs(dx)>=Math.abs(dy)?(dx>0?'dpad_right':'dpad_left'):(dy>0?'dpad_down':'dpad_up');
  else if(travel<10&&Date.now()-start.time<550)key='select';
  if(key)queueRapid('key',{key});
});
for(const event of ['pointercancel','lostpointercapture'])pad.addEventListener(event,cancelGesture);
pad.addEventListener('keydown',e=>{
  const key={ArrowUp:'dpad_up',ArrowDown:'dpad_down',ArrowLeft:'dpad_left',ArrowRight:'dpad_right',Enter:'select',' ':'select'}[e.key];
  if(key){e.preventDefault();if(!e.repeat)queueRapid('key',{key});}
});
$('ambient-toggle').addEventListener('click',()=>command('ambient',{enabled:!features.ambient,motion:!window.matchMedia('(prefers-reduced-motion: reduce)').matches},$('ambient-toggle')));
$('night-toggle').addEventListener('click',()=>command('night',{enabled:!features.night},$('night-toggle')));
document.querySelectorAll('[data-minutes]').forEach(button=>button.addEventListener('click',async()=>{
  const ok=await command('timer',{minutes:Number(button.dataset.minutes)},button,'Sleep timer set.');
  if(ok&&features){timerSelection={minutes:Number(button.dataset.minutes),deadline:features.sleepAt};renderTimer();}
}));
$('timer-cancel').addEventListener('click',async()=>{
  if(await command('timer',{minutes:0},$('timer-cancel'),'Sleep timer cancelled.'))document.querySelectorAll('[data-minutes]').forEach(b=>b.setAttribute('aria-pressed','false'));
});
$('power-tv').addEventListener('click',async()=>{
  if(!features?.power||!paired||!reachable||editing||powerPending!==null)return;
  const desired=!features.awake;powerPending=desired;state();
  await queueRapid('power',{awake:desired},$('power-tv'));
  powerPending=null;state();check(true);
});
document.addEventListener('visibilitychange',()=>{endEdit();state();held=false;stopHold();cancelGesture();clearRapid();clearFeedback();if(!document.hidden)check(true);});
window.addEventListener('blur',()=>{held=false;stopHold();cancelGesture();clearRapid();clearFeedback();});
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
$('keyboard-toggle').addEventListener('click',()=>{if(editing)return;const open=$('typing').hidden;$('typing').hidden=!open;$('keyboard-toggle').setAttribute('aria-expanded',String(open));if(open)$('text').focus();});
function typingTarget(){
  return features?.youtube===true&&keyboardPreference!=='tv'?'youtube':'tv';
}
function renderTypingTarget(){
  const youtube=typingTarget()==='youtube',input=$('text');
  $('text-target').querySelector('[value="youtube"]').disabled=features?.youtube!==true;
  $('text-target').value=youtube?'youtube':'tv';
  $('text-label').textContent=youtube?'Search YouTube':'Text';
  $('typing-send').textContent=youtube?'Search':'Send';
  input.placeholder=youtube?'Search YouTube…':'Type on TV…';
  if(input.type!==(youtube?'search':'text'))input.type=youtube?'search':'text';
  input.required=youtube;
}
$('text-target').addEventListener('change',()=>{
  const selected=$('text-target').value;
  if(selected==='youtube'||selected==='tv'){
    keyboardPreference=selected;try{localStorage.setItem('raven-keyboard-target',selected);}catch{}
  }
  $('text').setCustomValidity('');renderTypingTarget();scheduleViewport();
});
$('text').addEventListener('input',()=>$('text').setCustomValidity(''));
$('typing').addEventListener('submit',async event=>{
  event.preventDefault();const input=$('text'),youtube=typingTarget()==='youtube';
  if(youtube&&!input.value.trim()){input.setCustomValidity('Enter a search query.');input.reportValidity();return;}
  if(youtube)await queueRapid('youtube/search',{query:input.value.trim()},$('typing-send'),'YouTube search requested.');
  else await queueRapid('text',{text:input.value},$('typing-send'),'Keyboard request sent.');
});
$('forget').addEventListener('click',async()=>{
  if(busy)return;busy=true;mutationVersion++;state();
  try{await api('forget');nowPlaying=null;channelList=[];closeChannels();clearPhoto();appsList=[];appsLoaded=false;closeApps();paired=false;features=null;pairingOpen=false;$('pair-form').hidden=true;state();message('This phone is no longer paired.');}
  catch(e){message(e.message);}finally{busy=false;state();}
});
function validApps(raw){
  if(!Array.isArray(raw))throw new Error('The TV returned an unreadable app list.');
  const found=new Set();
  return raw.slice(0,64).filter(app=>app&&typeof app.id==='string'&&app.id.length<=200&&/^[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+$/.test(app.id)&&typeof app.name==='string'&&app.name.trim()&&!found.has(app.id)&&found.add(app.id)).map(app=>({id:app.id,name:app.name.trim().slice(0,100)}));
}
function renderAppsState(){
  const modern=features?.apps===true;
  $('apps-modern').hidden=!modern;$('apps-legacy').hidden=modern;
  $('apps-sheet').setAttribute('aria-busy',String(appsLoading||appActing));
  $('apps-error').textContent=appsFailure;
  $('apps-retry').hidden=!modern||!appsFailure;
  $('apps-retry').disabled=!paired||busy||rapidRunning;
  $('apps-filter').disabled=appsLoading||!appsLoaded;
  if(appsLoading)$('apps-count').textContent='Loading apps…';
  else if(appsLoaded){const filter=$('apps-filter').value.trim().toLocaleLowerCase(),count=appsList.filter(app=>app.id!=='app.flicky'&&app.name.toLocaleLowerCase().includes(filter)).length;$('apps-count').textContent=count?count+' app'+(count===1?'':'s'):filter?'No matching apps.':'No apps found.';}
  else $('apps-count').textContent='';
  $('apps-list').hidden=!appsLoaded||appsLoading;
  $('apps-store').hidden=!modern||!appsLoaded||appsLoading||!appsList.some(app=>app.id==='app.flicky');
  $('apps-store').disabled=!canAct()||rapidRunning||appActing;
  document.querySelectorAll('#apps-list button,#apps-legacy button').forEach(button=>button.disabled=!canAct()||rapidRunning||appActing||appsLoading);
}
function renderAppList(){
  const filter=$('apps-filter').value.trim().toLocaleLowerCase();
  const filtered=appsList.filter(app=>app.id!=='app.flicky'&&app.name.toLocaleLowerCase().includes(filter));
  $('apps-list').replaceChildren();
  $('apps-count').textContent=filtered.length?filtered.length+' app'+(filtered.length===1?'':'s'):filter?'No matching apps.':'No apps found.';
  for(const [index,app] of filtered.entries()){
    const row=document.createElement('div');row.className='app-cell';
    const open=document.createElement('button');open.className='app-open';open.setAttribute('aria-label','Open '+app.name);
    const name=document.createElement('span');name.textContent=app.name;
    const action=document.createElement('span');action.className='hint';action.textContent='Open';
    open.append(name,action);open.addEventListener('click',()=>appAction(app.id,'open'));
    const more=document.createElement('button');more.className='app-more';more.textContent='•••';more.setAttribute('aria-label','Actions for '+app.name);more.setAttribute('aria-expanded','false');
    const actions=document.createElement('div');actions.id='app-actions-'+index;actions.className='app-actions';actions.hidden=true;actions.setAttribute('role','group');actions.setAttribute('aria-label',app.name+' actions');
    more.setAttribute('aria-controls',actions.id);more.addEventListener('click',()=>{const show=actions.hidden;actions.hidden=!show;more.setAttribute('aria-expanded',String(show));});
    for(const [label,type] of [['App details','details'],['Uninstall on TV','uninstall']]){
      const button=document.createElement('button');button.textContent=label;button.addEventListener('click',()=>appAction(app.id,type));actions.append(button);
    }
    row.append(open,more,actions);$('apps-list').append(row);
  }
  renderAppsState();
}
async function loadApps(){
  if(!features?.apps||appsLoading||appActing)return;
  if(!canAct()||rapidRunning){appsFailure=reachable?'Wait for the current action, then try again.':'TV offline. Reconnect, then try again.';renderAppsState();return;}
  appsLoading=true;appsLoaded=false;appsFailure='';busy=true;mutationVersion++;state();
  try{
    const result=await api('apps');appsList=validApps(result.apps);appsLoaded=true;
    if(result.features)applyFeatures(result.features);renderAppList();
  }catch(error){appsFailure=error.message;}
  finally{appsLoading=false;busy=false;state();if(!$('apps-sheet').open&&document.activeElement===document.body)$('apps-toggle').focus({preventScroll:true});}
}
async function appAction(id,action){
  if(!appsLoaded||!appsList.some(app=>app.id===id)||!['open','details','uninstall'].includes(action)||!canAct()||rapidRunning||appActing)return;
  appActing=true;busy=true;mutationVersion++;appsFailure='';state();
  let success=false;
  try{
    const result=await api('apps/action',{id,action});
    const confirmed=validApps(result.apps);
    appsList=confirmed;if(result.features)applyFeatures(result.features);renderAppList();
    message(action==='uninstall'?'Confirm uninstall on the TV':action==='details'?'App details opened on the TV.':'');success=true;
  }catch(error){appsFailure=error.message;message(error.message);}
  finally{appActing=false;busy=false;state();if(success)closeApps();}
}
function closeApps(){
  if($('apps-sheet').open)$('apps-sheet').close();
}
$('apps-toggle').addEventListener('click',()=>{
  if(!paired||$('apps-sheet').open)return;
  held=false;stopHold();cancelGesture();clearRapid();
  appsFailure='';$('apps-filter').value='';renderAppsState();
  $('apps-sheet').showModal();$('apps-close').focus();
  if(features?.apps)loadApps();
});
$('apps-close').addEventListener('click',closeApps);
$('apps-sheet').addEventListener('close',()=>{setTimeout(()=>{const target=paired?$('apps-toggle'):$('show-code');if(!target.disabled)target.focus({preventScroll:true});},0);});
$('apps-sheet').addEventListener('keydown',event=>{
  if(event.key!=='Tab')return;
  const focusable=[...$('apps-sheet').querySelectorAll('button,input')].filter(item=>!item.disabled&&item.getClientRects().length);
  const first=focusable[0],last=focusable[focusable.length-1];
  if(event.shiftKey&&(document.activeElement===first||!focusable.includes(document.activeElement))){event.preventDefault();last?.focus();}
  else if(!event.shiftKey&&(document.activeElement===last||!focusable.includes(document.activeElement))){event.preventDefault();first?.focus();}
});
$('apps-sheet').addEventListener('click',event=>{
  if(event.target!==$('apps-sheet'))return;
  const rect=$('apps-sheet').getBoundingClientRect();
  if(event.clientX<rect.left||event.clientX>rect.right||event.clientY<rect.top||event.clientY>rect.bottom)closeApps();
});
$('apps-filter').addEventListener('input',renderAppList);
$('apps-retry').addEventListener('click',async()=>{if(!reachable)await check(true);loadApps();});
$('apps-store').addEventListener('click',()=>appAction('app.flicky','open'));


function renderBackground(){
  const background=features&&features.background;
  $('background-section').hidden=!paired||!background;
  if(!background)return;
  $('background-mode').textContent=(reachable?'':'Last checked: ')+(background.mode==='photo'?'Photo':'Motion');
  $('background-guidance').hidden=background.canChange;
  const guidance={permission:'On the TV: Apps → Remote settings → Allow photo backgrounds. Then reconnect.',collection:'Choose a single wallpaper in the TV launcher first.',launcher:'The TV launcher background is unavailable.'};
  $('background-guidance').textContent=guidance[background.reason]||'Background changes are unavailable on this TV.';
  $('background-preview').hidden=!photoBlob;
  $('background-choose').textContent=photoPreparing?'Preparing…':photoBlob?'Change photo':'Choose photo';
  $('background-choose').disabled=!background.canChange||photoUploading;
  $('background-file').disabled=!background.canChange||photoUploading;
  $('background-set').hidden=!photoBlob;
  $('background-set').textContent=photoUploading?'Setting…':'Set background';
  $('background-set').disabled=!photoBlob||photoPreparing||!background.canChange||!canAct()||rapidRunning;
  $('background-cancel').hidden=!photoBlob&&!photoPreparing;
  $('background-cancel').disabled=photoUploading;
  $('background-motion').hidden=!background.motionAvailable||background.mode!=='photo'||!!photoBlob||photoPreparing;
  $('background-motion').disabled=!background.canChange||!canAct()||rapidRunning;
}
let photoSourceURL=null;
function clearPhoto(){
  photoGeneration++;photoPreparing=false;photoBlob=null;
  if(photoURL)URL.revokeObjectURL(photoURL);
  if(photoSourceURL)URL.revokeObjectURL(photoSourceURL);
  photoURL=null;photoSourceURL=null;
  $('background-image').removeAttribute('src');$('background-file').value='';
  $('background-dimensions').textContent='';
}
// Inspect raster container chunks so animated files cannot become an accidental still.
function rasterType(bytes,mime){
  const word=(at,n)=>String.fromCharCode(...bytes.subarray(at,at+n));
  if(bytes[0]===255&&bytes[1]===216&&bytes[2]===255)return 'image/jpeg';
  const view=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
  if(bytes.length>=8&&word(0,8)==='\x89PNG\r\n\x1a\n'){
    for(let at=8;at+12<=bytes.length;){
      const length=view.getUint32(at);if(length>bytes.length-at-12)throw new Error('This photo is damaged. Choose another.');
      if(word(at+4,4)==='acTL')throw new Error('Choose a still photo, not an animated image.');
      at+=length+12;
    }
    return 'image/png';
  }
  if(bytes.length>=12&&word(0,4)==='RIFF'&&word(8,4)==='WEBP'){
    for(let at=12;at+8<=bytes.length;){
      const length=view.getUint32(at+4,true);if(length>bytes.length-at-8)throw new Error('This photo is damaged. Choose another.');
      const type=word(at,4);
      if(type==='ANIM'||type==='ANMF'||(type==='VP8X'&&length>0&&(bytes[at+8]&2)))throw new Error('Choose a still photo, not an animated image.');
      at+=8+length+(length%2);
    }
    return 'image/webp';
  }
  if(bytes.length>=16&&word(4,4)==='ftyp'&&['image/heic','image/heif'].includes(mime)){
    const size=view.getUint32(0);
    if(size<16||size>bytes.length)throw new Error('This photo is damaged. Choose another.');
    const brands=[word(8,4)];for(let at=16;at+4<=size;at+=4)brands.push(word(at,4));
    if(brands.some(brand=>['msf1','hevc','hevx','avis'].includes(brand)))throw new Error('Choose a still photo, not an image sequence.');
    if(brands.some(brand=>['heic','heix','mif1'].includes(brand)))return 'image/heic';
  }
  throw new Error('Choose a still JPEG, PNG, WebP or HEIC photo.');
}
async function preparePhoto(file){
  clearPhoto();const generation=photoGeneration;
  $('background-error').textContent='';photoPreparing=true;renderBackground();
  let sourceURL=null;
  try{
    if(!file||!file.size)throw new Error('Choose a photo.');
    if(file.size>25*1024*1024)throw new Error('Choose a photo under 25 MB.');
    const bytes=new Uint8Array(await file.arrayBuffer());
    if(generation!==photoGeneration)return;
    const type=rasterType(bytes,file.type);
    sourceURL=URL.createObjectURL(file);photoSourceURL=sourceURL;
    const image=new Image();
    await new Promise((resolve,reject)=>{image.onload=resolve;image.onerror=()=>reject(new Error(type==='image/heic'?'This browser cannot open HEIC. Choose a JPEG or PNG version.':'This photo could not be opened. Choose another.'));image.src=sourceURL;});
    if(generation!==photoGeneration)return;
    if(!image.naturalWidth||!image.naturalHeight||image.naturalWidth*image.naturalHeight>100000000)throw new Error('This photo is too large to prepare on this phone.');
    const width=Math.floor(Math.min(image.naturalWidth,image.naturalHeight*16/9,3840)/16)*16;
    if(width<160)throw new Error('Choose a photo at least 160 × 90 pixels.');
    const height=width*9/16,sourceWidth=Math.min(image.naturalWidth,image.naturalHeight*16/9),sourceHeight=sourceWidth*9/16;
    const canvas=document.createElement('canvas');canvas.width=width;canvas.height=height;
    const context=canvas.getContext('2d',{alpha:false});
    if(!context)throw new Error('Photo preparation is unavailable in this browser.');
    context.fillStyle='#000';context.fillRect(0,0,width,height);
    context.drawImage(image,(image.naturalWidth-sourceWidth)/2,(image.naturalHeight-sourceHeight)/2,sourceWidth,sourceHeight,0,0,width,height);
    const blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',.92));
    canvas.width=1;canvas.height=1;
    if(generation!==photoGeneration)return;
    if(!blob||blob.type!=='image/jpeg')throw new Error('This browser could not prepare the photo.');
    if(blob.size>6*1024*1024)throw new Error('Prepared photo is over 6 MB. Choose a smaller photo.');
    photoBlob=blob;photoURL=URL.createObjectURL(blob);$('background-image').src=photoURL;
    $('background-dimensions').textContent=width+' × '+height+' · Preview';
  }catch(error){if(generation===photoGeneration)$('background-error').textContent=error.message;}
  finally{
    if(sourceURL)URL.revokeObjectURL(sourceURL);
    if(photoSourceURL===sourceURL)photoSourceURL=null;
    if(generation===photoGeneration){photoPreparing=false;renderBackground();}
  }
}
$('background-choose').addEventListener('click',()=>{$('background-file').value='';$('background-file').click();});
$('background-file').addEventListener('change',()=>{const file=$('background-file').files[0];if(file)preparePhoto(file);});
$('background-cancel').addEventListener('click',()=>{clearPhoto();$('background-error').textContent='';renderBackground();$('background-choose').focus();});
$('background-set').addEventListener('click',async()=>{
  if(!photoBlob||photoPreparing||photoUploading||!canAct()||rapidRunning||!features?.background?.canChange)return;
  photoUploading=true;$('background-error').textContent='';renderBackground();
  const ok=await command('background/photo',photoBlob,$('background-set'),'Background set.');
  photoUploading=false;
  const confirmed=ok&&features?.background?.mode==='photo';
  if(confirmed)clearPhoto();
  else $('background-error').textContent=ok?'Background not confirmed. Reconnect to check the TV.':$('message').textContent;
  renderBackground();
  if(confirmed)$('background-choose').focus();
});
$('background-motion').addEventListener('click',async()=>{
  const ok=await command('background/motion',{},$('background-motion'));
  if(ok){message(features?.background?.mode==='motion'?'Motion background restored.':'Background not confirmed. Reconnect to check the TV.');$('background-choose').focus();}
});
window.addEventListener('pagehide',()=>{if(!photoUploading){clearPhoto();renderBackground();}});

let channelNotice='';
function programme(raw){
  if(!raw||typeof raw!=='object')return null;
  const text=(value,max)=>typeof value==='string'?value.slice(0,max):'';
  return {title:text(raw.title,200),plot:text(raw.plot,2400),start:text(raw.start,50),end:text(raw.end,50)};
}
function playing(raw){
  if(!raw||!(raw.channelId===null||(Number.isInteger(raw.channelId)&&raw.channelId>0))||typeof raw.channelName!=='string')return null;
  return {...programme(raw),channelId:raw.channelId,channelName:raw.channelName.slice(0,100),playing:raw.playing===true};
}
function programmeTime(item){
  const start=new Date(item?.start),end=new Date(item?.end);
  const time=date=>date.toLocaleTimeString([],{hour:'numeric',minute:'2-digit'});
  if(!Number.isFinite(start.getTime()))return '';
  return time(start)+(Number.isFinite(end.getTime())?' – '+time(end):'');
}
function renderChannels(){
  $('channels-open').disabled=!features?.channels||!paired||!reachable||editing||channelsLoading||channelTuning;
  $('channels-loading').hidden=!channelsLoading&&!channelTuning;
  $('channels-loading').textContent=channelTuning?'Opening channel…':'Opening Kodi guide…';
  $('channels-sheet').setAttribute('aria-busy',String(channelsLoading||channelTuning));
  $('channels-error').textContent=channelFailure;
  $('channels-notice').textContent=channelNotice;$('channels-notice').hidden=!channelNotice;
  $('channels-retry').hidden=!channelFailure||channelsLoading||channelTuning;
  $('channels-retry').disabled=!paired||!reachable||editing;
  $('channel-picker').hidden=!channelList.length;
  $('channel-select').disabled=channelsLoading||channelTuning||!paired||!reachable||editing;
  const selected=channelList.find(channel=>channel.id===Number($('channel-select').value));
  $('channel-watch').disabled=!selected||!canAct()||channelsLoading||channelTuning;
  $('channel-info').hidden=!selected;
  if(selected){
    $('channel-programme').textContent=selected.now?.title||'Programme information unavailable';
    $('channel-time').textContent=programmeTime(selected.now);
    $('channel-plot').textContent=selected.now?.plot||'';
    $('channel-next').textContent=selected.next?.title?'Next: '+selected.next.title+(programmeTime(selected.next)?' · '+programmeTime(selected.next):''):'';
  }
}
function closeChannels(){if($('channels-sheet').open)$('channels-sheet').close();}
async function loadChannels(){
  if(!paired||!reachable||editing||channelsLoading||channelTuning)return;
  channelsLoading=true;channelFailure='';channelNotice='';renderChannels();
  try{
    let result;
    for(let attempt=0;attempt<2;attempt++){
      try{result=await performRequest('channels',{});break;}
      catch(error){
        if(attempt||error.status!==503||!$('channels-sheet').open)throw error;
        await new Promise(resolve=>setTimeout(resolve,750));
        if(!$('channels-sheet').open)return;
      }
    }
    const seen=new Set();
    if(!Array.isArray(result.channels))throw new Error('Kodi returned an unreadable guide.');
    channelList=result.channels.slice(0,128).filter(channel=>channel&&Number.isInteger(channel.id)&&channel.id>0&&typeof channel.name==='string'&&channel.name.trim()&&!seen.has(channel.id)&&seen.add(channel.id)).map(channel=>({id:channel.id,name:channel.name.slice(0,100),now:programme(channel.now),next:programme(channel.next)}));
    if(!channelList.length)throw new Error('Kodi’s guide is still loading. Try again shortly.');
    nowPlaying=playing(result.nowPlaying);
    const previous=$('channel-select').value;$('channel-select').replaceChildren(new Option('Choose a channel',''));
    for(const channel of channelList)$('channel-select').add(new Option(channel.name,String(channel.id)));
    const selected=channelList.find(channel=>channel.id===nowPlaying?.channelId)||channelList.find(channel=>String(channel.id)===previous);
    if(selected)$('channel-select').value=String(selected.id);
  }catch(error){channelFailure=error.message;}
  finally{channelsLoading=false;renderChannels();}
}
$('channels-open').addEventListener('click',()=>{
  if(!paired||!reachable||editing)return;
  $('channels-sheet').showModal();loadChannels();
});
$('channels-close').addEventListener('click',()=>closeChannels());
$('channels-sheet').addEventListener('close',()=>{if(!$('controls').hidden)$('channels-open').focus({preventScroll:true});});
$('channels-retry').addEventListener('click',loadChannels);
$('channel-select').addEventListener('change',()=>{channelNotice='';renderChannels();});
$('channel-watch').addEventListener('click',async()=>{
  const selected=channelList.find(channel=>channel.id===Number($('channel-select').value));
  if(!selected||!canAct()||channelTuning)return;
  channelTuning=true;channelFailure='';channelNotice='';renderChannels();
  try{
    const result=await api('channel',{id:selected.id});
    nowPlaying=playing(result.nowPlaying);
    if(nowPlaying?.channelId===selected.id){closeChannels();switchTab('remote');}
    else channelNotice='Channel requested. Playback is starting; check the TV.';
  }catch(error){channelFailure=error.message;}
  finally{channelTuning=false;renderChannels();}
});
function renderGroupOrder(){
  for(const [index,id] of groupOrder.entries()){
    const group=document.querySelector('[data-group="'+id+'"]');
    $('remote-groups').append(group);
    group.querySelector('[data-move="-1"]').disabled=index===0;
    group.querySelector('[data-move="1"]').disabled=index===groupOrder.length-1;
  }
}
function saveGroupOrder(){try{localStorage.setItem('raven-layout-v3',JSON.stringify({version:3,order:groupOrder}));}catch{$('layout-announcement').textContent='Layout changed for this visit. This browser could not save it.';}}
function endEdit(){
  editing=false;
  $('controls').classList.remove('editing');$('layout-toolbar').hidden=true;
  document.querySelectorAll('.group-moves').forEach(element=>element.hidden=true);
  renderGroupOrder();
}
function beginEdit(){
  if(!paired||!reachable)return;
  held=false;stopHold();cancelGesture();clearRapid();
  $('typing').hidden=true;$('keyboard-toggle').setAttribute('aria-expanded','false');
  clearFeedback();settingsOpen=false;editing=true;
  $('controls').classList.add('editing');$('layout-toolbar').hidden=false;
  document.querySelectorAll('.group-moves').forEach(element=>element.hidden=false);
  $('layout-announcement').textContent='Editing layout. Use Move up and Move down to arrange the three groups. TV controls are paused.';
  renderGroupOrder();state();$('layout-done').focus({preventScroll:true});
}
$('settings-open').addEventListener('click',()=>{switchTab(settingsOpen?'remote':'settings',true);});
$('settings-back').addEventListener('click',()=>{switchTab('remote');$('settings-open').focus({preventScroll:true});});
$('edit-layout').addEventListener('click',beginEdit);
$('layout-done').addEventListener('click',()=>{endEdit();state();$('settings-open').focus({preventScroll:true});});
$('layout-reset').addEventListener('click',()=>{groupOrder=[...defaultGroupOrder];renderGroupOrder();saveGroupOrder();$('layout-announcement').textContent='Default layout restored: Navigation, Playback, Volume.';});
for(const button of document.querySelectorAll('[data-move]'))button.addEventListener('click',()=>{
  if(!editing)return;
  const group=button.closest('[data-group]'),from=groupOrder.indexOf(group.dataset.group),to=from+Number(button.dataset.move);
  if(to<0||to>=groupOrder.length)return;
  [groupOrder[from],groupOrder[to]]=[groupOrder[to],groupOrder[from]];
  renderGroupOrder();saveGroupOrder();
  const label=group.querySelector('.group-label').textContent.trim();
  $('layout-announcement').textContent=label+' moved to position '+(to+1)+' of 3.';
  // Keep focus visible when the move reaches an edge and disables its button.
  const target=button.disabled?group.querySelector('[data-move="'+(-Number(button.dataset.move))+'"]'):button;
  target.focus({preventScroll:true});
});
function scheduleViewport(){
  if(!viewportFrame)viewportFrame=requestAnimationFrame(updateViewport);
}
function updateViewport(){
  viewportFrame=0;
  const root=document.documentElement,main=document.querySelector('main');
  const zoomed=(window.visualViewport?.scale||1)>1.01;
  const height=Math.max(1,zoomed?window.innerHeight:(window.visualViewport?.height||window.innerHeight));
  const value=height+'px';if(root.style.getPropertyValue('--viewport-height')!==value)root.style.setProperty('--viewport-height',value);
  const focused=document.activeElement;
  const typing=!!focused&&focused.matches('input,textarea,select,[contenteditable="true"]');
  const remote=paired&&!settingsOpen&&!editing&&$('typing').hidden&&!typing&&!document.querySelector('dialog[open]');
  if(root.classList.contains('remote-view')!==remote)root.classList.toggle('remote-view',remote);
  const fit=!zoomed&&remote&&main.scrollHeight<=height+1&&main.scrollWidth<=root.clientWidth+1;
  if(root.classList.contains('remote-fits')!==fit){root.classList.toggle('remote-fits',fit);if(fit)window.scrollTo(0,0);}
}
const sizeObserver=new ResizeObserver(scheduleViewport);
sizeObserver.observe(document.querySelector('main'));sizeObserver.observe($('remote-groups'));sizeObserver.observe(document.querySelector('header'));
new MutationObserver(scheduleViewport).observe(document.body,{subtree:true,childList:true,characterData:true,attributes:true,attributeFilter:['hidden','open']});
window.addEventListener('resize',scheduleViewport);
window.visualViewport?.addEventListener('resize',scheduleViewport);
window.visualViewport?.addEventListener('scroll',scheduleViewport);
document.addEventListener('focusin',scheduleViewport);document.addEventListener('focusout',scheduleViewport);
renderGroupOrder();navigationMode(mode);check();scheduleViewport();
setInterval(()=>{if(!document.hidden)renderTimer();},1000);
setInterval(()=>{if(!document.hidden)check(true);},15000);

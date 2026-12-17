'use strict';
const $=id=>document.getElementById(id);
let paired=false, reachable=false, busy=false, holdTimer, held=false, cooldown=0;
let pairingOpen=false;
function message(text=''){$('message').textContent=text;}
function state(){
  $('status-text').textContent=reachable?(paired?'Paired · TV reachable':'Ready to pair'):'TV isn’t reachable';
  $('status').classList.toggle('ready',reachable&&paired);
  $('controls').hidden=!paired;
  $('pairing').hidden=paired;
  document.querySelectorAll('#controls button,#controls input').forEach(b=>b.disabled=!reachable||!paired);
  $('show-code').disabled=!reachable||cooldown>0;
  $('pair-form').querySelector('button').disabled=!reachable||cooldown>0;
  $('reconnect').hidden=reachable;
}
function stopHold(){clearTimeout(holdTimer);holdTimer=null;}
async function api(route,data={}){
  const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),10000);
  try{
    const response=await fetch('/api/'+route,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data),credentials:'same-origin',signal:controller.signal});
    let result;try{result=await response.json();}catch{throw new Error('The TV returned an unreadable response. Try again.');}
    if(!response.ok){
      if(response.status===401){paired=false;pairingOpen=false;$("pair-form").hidden=true;state();}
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
async function check(){
  $('status-text').textContent='Checking TV…';
  try{const s=await api('status');paired=s.paired;reachable=s.reachable;state();if(!reachable)message('Turn on the TV. If it’s asleep off Wi-Fi, use its physical remote.');else message();}
  catch(e){state();message(e.message);}
}
async function press(button){
  if(busy||!paired||!reachable||button.disabled)return;
  busy=true;
  try{
    if(button.dataset.key)await api('key',{key:button.dataset.key});
    else if(button.dataset.app)await api('app',{app:button.dataset.app});
    else await api('media',{action:button.dataset.media,...(button.dataset.direction?{direction:button.dataset.direction}:{})});
    message();button.classList.add('pressed');setTimeout(()=>button.classList.remove('pressed'),130);
  }catch(e){stopHold();message(e.message);}
  finally{busy=false;}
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
document.addEventListener('visibilitychange',()=>{held=false;stopHold();if(!document.hidden)check();});
window.addEventListener('blur',()=>{held=false;stopHold();});
$('show-code').addEventListener('click',async()=>{
  if(cooldown)return;$('show-code').disabled=true;
  try{await api('pair/start');pairingOpen=true;$('pair-form').hidden=false;message('Enter the four digits shown on the TV.');$('pin').focus();}
  catch(e){message(e.message);}finally{state();}
});
$('pair-form').addEventListener('submit',async e=>{
  e.preventDefault();if(cooldown||!pairingOpen)return;const pin=$('pin').value.trim();if(!/^\d{4}$/.test(pin)){message('Enter the four-digit TV code.');return;}
  const submit=$('pair-form').querySelector('button');submit.disabled=true;
  try{await api('pair/verify',{pin});$('pin').value='';await check();if(paired&&reachable)document.querySelector('.ok').focus({preventScroll:true});}
  catch(error){message(error.message);$('pin').select();}finally{state();}
});
$('reconnect').addEventListener('click',check);
$('connection-toggle').addEventListener('click',()=>{const open=$('connection-panel').hidden;$('connection-panel').hidden=!open;$('connection-toggle').setAttribute('aria-expanded',String(open));});
$('keyboard-toggle').addEventListener('click',()=>{const open=$('typing').hidden;$('typing').hidden=!open;$('keyboard-toggle').setAttribute('aria-expanded',String(open));if(open)$('text').focus();});
$('typing').addEventListener('submit',async e=>{e.preventDefault();if(busy)return;busy=true;try{await api('text',{text:$('text').value});message('Text sent to the TV.');}catch(error){message(error.message);}finally{busy=false;}});
$('forget').addEventListener('click',async()=>{try{await api('forget');paired=false;pairingOpen=false;$('pair-form').hidden=true;state();message('This phone is no longer paired.');}catch(e){message(e.message);}});
check();

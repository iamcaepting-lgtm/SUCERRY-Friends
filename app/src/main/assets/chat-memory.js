(() => {
  // Native ChatMemory checks the currently configured trusted origin before injecting.
  if (!['http:', 'https:'].includes(location.protocol)) return false;
  if (window.__sucerryReading) return true;
  const context=()=>window.SillyTavern?.getContext?.();
  const c=context(), events=c?.eventSource, type=(c?.event_types||c?.eventTypes)?.CHAT_CHANGED;
  const box=document.getElementById('chat');
  if (!box||!events||!type||typeof events.on!=='function') return false;
  const prefix='sucerry.reading.v2:';
  const identify=()=>{
    const x=context(), id=x?.chatId??x?.getCurrentChatId?.();
    if(typeof id!=='string'||!id.trim())return null;
    const group=x.groupId;
    if(group!==null&&group!==undefined&&String(group)!=='')return JSON.stringify(['group',String(group),id]);
    const avatar=x.characters?.[x.characterId]?.avatar;
    return typeof avatar==='string'&&avatar?JSON.stringify(['solo',avatar,id]):null;
  };
  let active=identify(), enabled=false, attached=false, timer=0, pending=null, epoch=0, manual=false, restoring=false;
  const read=id=>{try{return JSON.parse(localStorage.getItem(prefix+id)||'null')}catch{return null}};
  const flush=()=>{
    clearTimeout(timer);timer=0;
    if(!pending)return;
    const p=pending;pending=null;
    try{localStorage.setItem(prefix+p.key,JSON.stringify(p.value))}catch{}
  };
  // Geometry is read only on scroll settle, never once per frame.
  const anchor=()=>{
    if(box.scrollHeight-box.clientHeight-box.scrollTop<=32)return {bottom:true};
    const top=box.getBoundingClientRect().top, nodes=box.querySelectorAll('.mes[mesid]');
    let lo=0,hi=nodes.length;
    while(lo<hi){const m=(lo+hi)>>1;if(nodes[m].getBoundingClientRect().bottom<=top)lo=m+1;else hi=m;}
    const node=nodes[lo];
    if(!node)return null;
    return {id:node.getAttribute('mesid'),offset:Math.round(node.getBoundingClientRect().top-top)};
  };
  const capture=()=>{if(!enabled||!manual||restoring||!active||identify()!==active)return;const value=anchor();if(value){pending={key:active,value};flush();}};
  const touched=()=>{manual=true;epoch++;restoring=false;};
  const scrolling=()=>{if(!enabled||!manual||restoring||!active)return;clearTimeout(timer);timer=setTimeout(capture,350);};
  const restore=()=>{
    const id=active, token=++epoch;
    if(!enabled||!id)return;
    const saved=read(id);if(!saved)return;
    restoring=true;
    requestAnimationFrame(()=>requestAnimationFrame(()=>{
      if(token!==epoch)return;
      if(!enabled||active!==id||identify()!==id){restoring=false;return;}
      if(saved.bottom)box.scrollTop=box.scrollHeight;
      else if(typeof saved.id==='string'&&Number.isFinite(saved.offset)){
        const node=Array.from(box.querySelectorAll('.mes[mesid]')).find(m=>m.getAttribute('mesid')===saved.id);
        if(node)box.scrollTop+=node.getBoundingClientRect().top-box.getBoundingClientRect().top-saved.offset;
      }
      // Don't load old history or automatically open chats.
      restoring=false;
    }));
  };
  const changed=()=>{flush();epoch++;manual=false;restoring=false;active=identify();if(enabled)restore();};
  const visibility=()=>{if(document.hidden){capture();flush();}};
  const attach=()=>{if(attached)return;attached=true;box.addEventListener('pointerdown',touched,{passive:true});box.addEventListener('touchstart',touched,{passive:true});box.addEventListener('wheel',touched,{passive:true});box.addEventListener('scroll',scrolling,{passive:true});document.addEventListener('visibilitychange',visibility);window.addEventListener('pagehide',visibility);events.on(type,changed);};
  // Older event emitters might not provide off; inert callback is then retained just once.
  let eventBound=true;
  const detach=()=>{if(!attached)return;attached=false;box.removeEventListener('pointerdown',touched);box.removeEventListener('touchstart',touched);box.removeEventListener('wheel',touched);box.removeEventListener('scroll',scrolling);document.removeEventListener('visibilitychange',visibility);window.removeEventListener('pagehide',visibility);if(typeof events.off==='function'){events.off(type,changed);eventBound=false;}else if(typeof events.removeListener==='function'){events.removeListener(type,changed);eventBound=false;}};
  // Only one binding even after repeated OFF/ON if the emitter cannot unsubscribe.
  const bind=()=>{if(attached)return;if(!eventBound){attach();eventBound=true;}else{attached=true;box.addEventListener('pointerdown',touched,{passive:true});box.addEventListener('touchstart',touched,{passive:true});box.addEventListener('wheel',touched,{passive:true});box.addEventListener('scroll',scrolling,{passive:true});document.addEventListener('visibilitychange',visibility);window.addEventListener('pagehide',visibility);}};
  eventBound=false;
  window.__sucerryReading={configure(on){on=!!on;if(on===enabled)return;if(!on){capture();flush();enabled=false;epoch++;manual=false;restoring=false;detach();return;}enabled=true;active=identify();bind();restore();},flush(){capture();flush();},clear(){clearTimeout(timer);pending=null;epoch++;manual=false;restoring=false;try{for(let i=localStorage.length-1;i>=0;i--){const k=localStorage.key(i);if(k?.startsWith(prefix))localStorage.removeItem(k);}return true}catch{return false}}};
  return true;
})()

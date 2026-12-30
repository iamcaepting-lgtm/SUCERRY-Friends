(() => {
 const boxRoot=document.querySelector('#chat');
 if(!boxRoot||boxRoot.dataset.suSelection)return '';
 boxRoot.dataset.suSelection='1';
 function addButton(menu){
   if(!menu||menu.querySelector('.suSelectAction'))return;
   const button=document.createElement('button');
   button.type='button';
   button.className='mes_button suSelectAction';
   button.title='메시지 선택 삭제';
   button.textContent='선택 삭제';
   button.style.cssText='width:auto!important;min-width:fit-content;white-space:nowrap;font:600 12px sans-serif!important;color:inherit;background:transparent;border:1px solid currentColor;border-radius:10px;padding:5px 7px;cursor:pointer';
   menu.prepend(button);
 }
 // Add the action only when a menu opens. Also handle permanently expanded controls.
 if(!boxRoot.querySelector('.extraMesButtonsHint')&&boxRoot.querySelector('.extraMesButtons'))
   boxRoot.querySelectorAll('.mes_buttons .extraMesButtons').forEach(addButton);
 boxRoot.addEventListener('pointerdown',e=>{
   const menu=e.target.closest?.('.mes_buttons .extraMesButtonsHint')?.parentElement.querySelector('.extraMesButtons');
   if(menu)addButton(menu);
 },{capture:true,passive:true});
 boxRoot.addEventListener('click',e=>{
   const hint=e.target.closest?.('.extraMesButtonsHint');
   if(hint)addButton(hint.parentElement.querySelector('.extraMesButtons'));
   const button=e.target.closest?.('.mes_buttons .extraMesButtons .suSelectAction');
   if(!button||document.getElementById('suSelect'))return;
   e.preventDefault();e.stopImmediatePropagation();
   const message=button.closest('.mes[mesid]');
   if(!message)return;
   const error=start(message);
   if(error)warn(error);
 },true);
 const warn=msg=>window.toastr?.warning ? window.toastr.warning(msg) : alert(msg);
 function start(first){
 const ctx=()=>window.SillyTavern?.getContext?.(), c=ctx(), box=document.querySelector('#chat');
 const key=x=>JSON.stringify([x?.groupId,x?.characterId,x?.getCurrentChatId?.()??x?.chatId]);
 if(document.getElementById('suSelect'))return '이미 선택 중이야.';
 if(!box||!c?.chat?.length||!(c.getCurrentChatId?.()??c.chatId))return '채팅을 먼저 열어 줘.';
 const chat=c.chat, initial=chat.slice(), id=key(c), selected=new Set();
 const bar=document.createElement('section');bar.id='suSelect';
 bar.innerHTML='<style>#suSelect{position:fixed;z-index:2147483646;top:calc(8px + env(safe-area-inset-top,0px));left:50%;transform:translateX(-50%);padding:8px 12px;border-radius:18px;background:#fff3f7;color:#653749;box-shadow:0 2px 14px #0003;font:14px sans-serif;white-space:nowrap}#suSelect button{border:0;border-radius:12px;padding:10px;background:#904461;color:white;margin-left:7px}#chat .mes.suPicked{outline:3px solid #f180ac!important;outline-offset:-4px;background:#ef83ac24!important}</style><span></span><button type="button">취소</button><button type="button">삭제</button>';
 document.body.append(bar);
 const [cancel,del]=bar.querySelectorAll('button'),status=bar.querySelector('span');
 let busy=false, ready=false, confirming=false, core={}, groups={};
 function clean(){
   document.removeEventListener('click',pick,true);
   document.removeEventListener('keydown',esc);
   box.querySelectorAll('.suPicked').forEach(n=>n.classList.remove('suPicked'));
   bar.remove();
   if(c.event_types?.CHAT_CHANGED)c.eventSource?.off?.(c.event_types.CHAT_CHANGED,clean);
 }
 function esc(e){if(!busy&&e.key==='Escape')clean()}
 // Before deleteMessage was exported, ST edited the live array and renumbered visible rows.
 function legacy(x){
   return core.chat===chat && typeof x.saveChat==='function' &&
     typeof x.eventSource?.emit==='function' && x.event_types?.MESSAGE_DELETED &&
     typeof core.hideSwipeButtons==='function' && typeof core.showSwipeButtons==='function';
 }
 function removeLegacy(x,indices){
   const rows=[...box.querySelectorAll(':scope > .mes[mesid]')];
   const offset=chat.length-rows.length;
   if(!rows.length||offset<0||rows.some((row,j)=>row.getAttribute('mesid')!==String(offset+j))||
     indices.some(i=>!rows[i-offset]?.classList.contains('suPicked')))
     throw Error('화면의 메시지 번호가 달라졌어. 다시 선택해 줘.');
   if(core.chat_metadata)core.chat_metadata.tainted=true;
   for(const i of indices){
     chat.splice(i,1);
     initial.splice(i,1);
     rows[i-offset].remove();
     rows.splice(i-offset,1);
   }
   rows.forEach((row,j)=>{
     row.setAttribute('mesid',String(offset+j));
     const label=row.querySelector('.mesIDDisplay');
     if(label)label.textContent='#'+(offset+j);
     row.classList.toggle('last_mes',j===rows.length-1);
   });
 }
 function issue(){
   const x=ctx();
   if(!bar.isConnected||!box.isConnected||!x||key(x)!==id||x.chat!==chat||
      chat.length!==initial.length||initial.some((m,i)=>chat[i]!==m))return '대화가 바뀌었어. 다시 선택해 줘.';
   if(core.chatLoadFailed||core.isChatLoading||core.isChatSaving)return '채팅을 불러오거나 저장 중이야. 완료 후 다시 시도해 줘.';
   const generating=typeof x.isGenerating==='function'?x.isGenerating():
     typeof x.isGenerating==='boolean'?x.isGenerating:
     typeof core.isGenerating==='function'?core.isGenerating():
     typeof core.is_send_press==='boolean'&&(!x.groupId||typeof groups.is_group_generating==='boolean')?
       core.is_send_press||!!groups.is_group_generating:null;
   if(generating===null||(typeof (x.deleteMessage??core.deleteMessage)!=='function'&&!legacy(x)))return '이 버전에서 안전한 삭제 기능을 확인할 수 없어.';
   if(generating||box.querySelector('#curEditTextarea,.reasoning_edit_textarea'))return '생성이나 편집을 마친 뒤 시도해 줘.';
 }
 function update(){
   status.textContent=confirming?selected.size+'개와 스와이프 삭제?':selected.size?selected.size+'개 선택':'메시지를 눌러 선택';
   del.textContent=confirming?'영구 삭제':'삭제';
   del.disabled=!ready||!selected.size;
 }
 function pick(e){
   const n=e.target.closest?.('.mes[mesid]');
   if(!n||!box.contains(n))return;
   e.preventDefault();e.stopImmediatePropagation();
   if(!ready||busy)return;
   const problem=issue();if(problem){clean();warn(problem);return}
   toggle(n);
 }
 function toggle(n){
   const raw=n.getAttribute('mesid');if(!/^\d+$/.test(raw)||!chat[Number(raw)])return;
   const i=Number(raw);
   if(selected.has(i))selected.delete(i);else selected.add(i);
   confirming=false;n.classList.toggle('suPicked',selected.has(i));update();
 }
 del.onclick=async()=>{
   if(!ready||busy||!selected.size)return;
   if(!confirming){confirming=true;update();return}
   busy=true;del.disabled=cancel.disabled=true;
   let count=0,timer;
   try{
     const indices=[...selected].sort((a,b)=>b-a);
     const precheck=issue();if(precheck)throw Error(precheck);
     const current=ctx();
     const fallback=typeof (current.deleteMessage??core.deleteMessage)!=='function';
     if(fallback){
       removeLegacy(current,indices);
       count=indices.length;
     }else for(const i of indices){
       const problem=issue();if(problem)throw Error(problem);
       if(!box.querySelector('.mes.suPicked[mesid="'+i+'"]'))throw Error('선택한 메시지를 다시 확인해 줘.');
       status.textContent='삭제 중 '+(count+1)+' / '+selected.size;
       const x=ctx();
       await (x.deleteMessage??core.deleteMessage).call(x,i,undefined,false,false);
       initial.splice(i,1);
       if(chat.length!==initial.length||initial.some((m,j)=>chat[j]!==m))throw Error('삭제 결과를 확인해 줘.');
       count++;
     }
     const problem=issue();if(problem)throw Error(problem);
     const x=ctx();
     if(typeof x.saveChat==='function'){
       status.textContent='저장 중…';
       const saving=x.saveChat();
       if(fallback){
         Promise.resolve().then(async()=>{
           if(key(ctx())!==id||ctx().chat!==chat)return;
           core.hideSwipeButtons();core.showSwipeButtons();
           await x.eventSource.emit(x.event_types.MESSAGE_DELETED,chat.length);
         }).catch(err=>console.error('SUCERRY refresh',err));
       }
       await Promise.race([saving,new Promise((_,reject)=>{
         timer=setTimeout(()=>reject(Error('저장 지연 중이야. 채팅을 확인해 줘.')),15000);
       })]);
     }
   }catch(err){console.error('SUCERRY selection',err);warn(count+'개 삭제 반영 후 중단. '+err.message+' 저장 여부를 확인해 줘.')}
   finally{clearTimeout(timer);clean()}
 };
 cancel.onclick=clean;document.addEventListener('click',pick,true);document.addEventListener('keydown',esc);
 if(c.event_types?.CHAT_CHANGED&&c.eventSource?.off)c.eventSource.on(c.event_types.CHAT_CHANGED,clean);
 status.textContent='확인 중…';del.disabled=true;
 (async()=>{
   const script=[...document.scripts].find(s=>s.type==='module'&&s.src&&new URL(s.src).pathname==='/script.js');
   if(script)core=await import(script.src).catch(()=>({}));
   if(c.groupId&&c.isGenerating==null&&!core.isGenerating&&core.is_send_press!==undefined)
     groups=await import('/scripts/group-chats.js').catch(()=>({}));
   if(!bar.isConnected)return;
   const problem=issue();if(problem){clean();warn(problem);return}
   if(!box.contains(first)){clean();return}
   ready=true;toggle(first);update();
 })().catch(err=>{clean();console.error(err);warn('선택 메뉴를 열 수 없어.')});
 return '';
 }
 return '';
})()

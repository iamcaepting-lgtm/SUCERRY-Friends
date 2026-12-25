(() => {
 const ctx=()=>window.SillyTavern?.getContext?.(), c=ctx(), box=document.querySelector('#chat');
 const key=x=>JSON.stringify([x?.groupId,x?.characterId,x?.getCurrentChatId?.()??x?.chatId]);
 if(document.getElementById('suSelect'))return '이미 선택 중이야.';
 if(!box||!c?.chat?.length||!(c.getCurrentChatId?.()??c.chatId))return '채팅을 먼저 열어 줘.';
 if(typeof c.deleteMessage!=='function'||typeof c.isGenerating!=='function')return '이 실리태번 버전에서는 선택 삭제를 지원하지 않아.';
 const chat=c.chat, initial=chat.slice(), id=key(c), set=new Map();
 const stable=()=>{const x=ctx();return x&&key(x)===id&&x.chat===chat&&!x.isGenerating()&&!box.querySelector('#curEditTextarea')&&chat.length===initial.length&&initial.every((m,i)=>chat[i]===m)};
 if(!stable())return '생성이나 편집을 마친 뒤 다시 시도해 줘.';
 const bar=document.createElement('section');bar.id='suSelect';
 bar.innerHTML='<style>#suSelect{position:fixed;z-index:2147483646;top:8px;left:50%;transform:translateX(-50%);padding:8px 12px;border-radius:18px;background:#fff3f7;color:#653749;box-shadow:0 2px 14px #0003;font:14px sans-serif;white-space:nowrap}#suSelect button{border:0;border-radius:12px;padding:10px;background:#904461;color:white;margin-left:7px}#chat .mes.suPicked{outline:3px solid #f180ac!important;outline-offset:-4px;background:#ef83ac24!important}</style><span></span><button>취소</button><button>삭제</button>';
 document.body.append(bar);
 const [cancel,del]=bar.querySelectorAll('button'),status=bar.querySelector('span');
 const update=()=>{status.textContent=set.size?set.size+'개 선택':'메시지를 눌러 선택';del.disabled=!set.size};
 let busy=false;
 function clean(){box.removeEventListener('click',pick,true);box.querySelectorAll('.suPicked').forEach(n=>n.classList.remove('suPicked'));bar.remove();document.removeEventListener('keydown',esc);c.eventSource?.off?.(c.event_types?.CHAT_CHANGED,clean)}
 function esc(e){if(!busy&&e.key==='Escape')clean()}
 function pick(e){
   const n=e.target.closest('.mes[mesid]');if(!n)return;
   e.preventDefault();e.stopImmediatePropagation();if(busy)return;
   if(!stable()){clean();alert('대화 상태가 바뀌어 선택을 취소했어.');return}
   const i=Number(n.getAttribute('mesid'));if(!Number.isInteger(i)||!chat[i])return;
   if(set.has(i))set.delete(i);else set.set(i,n);
   n.classList.toggle('suPicked',set.has(i));update()
 }
 del.onclick=async()=>{
   if(busy||!set.size||!confirm('선택한 메시지 '+set.size+'개와 해당 스와이프를 삭제할까? 되돌릴 수 없어.'))return;
   busy=true;del.disabled=cancel.disabled=true;
   let count=0;
   try{
    for(const [i,n] of [...set].sort((a,b)=>b[0]-a[0])){
     if(!stable()||!n.isConnected||Number(n.getAttribute('mesid'))!==i)throw Error();
     status.textContent='삭제 중 '+(count+1)+' / '+set.size;
     await c.deleteMessage(i,undefined,false,false);
     initial.splice(i,1);count++;
     if(!stable())throw Error();
    }
   }catch{alert('삭제를 중단했어. 일부 메시지가 삭제됐을 수 있어. 채팅을 확인해 줘.')}
   finally{clean()}
 };
 cancel.onclick=clean;box.addEventListener('click',pick,true);document.addEventListener('keydown',esc);
 if(c.event_types?.CHAT_CHANGED&&c.eventSource?.off)c.eventSource.on(c.event_types.CHAT_CHANGED,clean);
 update();return '';
})()

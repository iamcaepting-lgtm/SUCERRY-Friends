package com.sucerry.friends;

/** No JavaScript interface or polling. The console marker only requests hiding the IME. */
final class KeyboardAfterSend {
    static final String MARKER="SUCERRY_LOCAL_HIDE_IME_1";
    static String script(boolean enabled){return "(()=>{const enabled="+enabled+";"+BODY+"})()";}
    private static final String BODY="""
        const old=window.__sucerryKeyboard;
        if(old){old.enabled=enabled;old.suppress=false;return true;}
        if(!enabled)return true;
        const c=window.SillyTavern?.getContext?.(),e=c?.eventSource,t=c?.event_types;
        if(!e||!t?.MESSAGE_SENT)return false;
        const state={enabled:true,suppress:false};window.__sucerryKeyboard=state;
        const box=()=>document.getElementById('send_textarea');
        const hide=()=>{if(!state.enabled||!state.suppress||document.hidden)return;
          const b=box();if(!b)return;
          if(document.activeElement===b){b.blur();console.info('SUCERRY_LOCAL_HIDE_IME_1');}};
        const sent=id=>{if(!state.enabled||document.hidden)return;
          const m=window.SillyTavern?.getContext?.()?.chat?.[id];if(!m?.is_user||m.is_system)return;
          state.suppress=true;const b=box(),a=document.activeElement;
          if(b&&(a===b||!a?.matches?.('input,textarea,[contenteditable=true]'))){if(a===b)b.blur();console.info('SUCERRY_LOCAL_HIDE_IME_1');}
          requestAnimationFrame(hide);};
        e.on(t.MESSAGE_SENT,sent);
        if(t.CHAT_CHANGED)e.on(t.CHAT_CHANGED,()=>{state.suppress=false;});
        document.addEventListener('focusin',ev=>{if(ev.target===box())hide();},true);
        document.addEventListener('pointerdown',ev=>{if(ev.target===box()||ev.target?.closest?.('#send_textarea'))state.suppress=false;},true);
        document.addEventListener('keydown',ev=>{if(ev.key==='Tab')state.suppress=false;},true);
        return true;
        """;
}

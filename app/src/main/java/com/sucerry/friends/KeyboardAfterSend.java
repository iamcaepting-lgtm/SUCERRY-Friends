package com.sucerry.friends;

/** Bounded, event-driven IME suppression; intentional editing always takes priority. */
final class KeyboardAfterSend {
    static final String MARKER="SUCERRY_LOCAL_HIDE_IME_1";
    static String script(boolean enabled){return "(()=>{const enabled="+enabled+";"+BODY+"})()";}
    private static final String BODY="""
        const old=window.__sucerryKeyboard;
        if(old){old.enabled=enabled;old.until=0;old.drawerUntil=0;return true;}
        if(!enabled)return true;
        const c=window.SillyTavern?.getContext?.(),e=c?.eventSource,t=c?.event_types;
        if(!e||!t?.MESSAGE_SENT)return false;
        const state={enabled:true,until:0,drawerUntil:0};window.__sucerryKeyboard=state;
        const box=()=>document.getElementById('send_textarea');
        const editable='textarea,input:not([type]),input[type=text],input[type=search],input[type=password],input[type=number],input[type=email],input[type=url],input[type=tel],[contenteditable]:not([contenteditable=false])';
        const reset=()=>{state.until=0;state.drawerUntil=0;};
        const marker=()=>console.info('SUCERRY_LOCAL_HIDE_IME_1');
        const hide=()=>{if(!state.enabled||document.hidden)return;
          const a=document.activeElement,b=box(),now=performance.now();
          if(a===b&&b&&(now<state.until||now<state.drawerUntil)){b.blur();marker();}
          else if(now<state.drawerUntil&&a?.matches?.(editable)&&a?.closest?.('.drawer-content,#top-settings-holder,#right-nav-panel,#left-nav-panel')){a.blur();marker();}
        };
        const sent=id=>{if(!state.enabled||document.hidden)return;
          const m=window.SillyTavern?.getContext?.()?.chat?.[id];if(!m?.is_user||m.is_system)return;
          state.until=performance.now()+850;state.drawerUntil=0;const b=box(),a=document.activeElement;
          if(b&&(a===b||!a?.matches?.(editable))){if(a===b)b.blur();marker();}
          requestAnimationFrame(hide);
        };
        e.on(t.MESSAGE_SENT,sent);
        if(t.CHAT_CHANGED)e.on(t.CHAT_CHANGED,reset);
        document.addEventListener('focusin',hide,true);
        document.addEventListener('pointerdown',ev=>{
          reset();if(!state.enabled)return;
          const a=ev.target;
          if(a?.closest?.(editable+',label'))return;
          if(a?.closest?.('.drawer-toggle,#top-settings-holder,.drawer-content,#right-nav-panel,#left-nav-panel')){
            state.drawerUntil=performance.now()+550;
            requestAnimationFrame(hide);
          }
        },true);
        document.addEventListener('keydown',reset,true);
        document.addEventListener('visibilitychange',reset);
        return true;
        """;
}

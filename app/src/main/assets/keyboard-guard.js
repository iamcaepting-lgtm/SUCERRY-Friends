(() => {
    if (window.__sucerryKeyboardGuard) return;
    function editable(node) {
        if (!(node instanceof Element)) return null;
        const field = node.closest('input,textarea,[contenteditable]') ||
            node.closest('label')?.control || (node.isContentEditable ? node : null);
        if (!field || field.disabled || field.readOnly) return null;
        if (field instanceof HTMLInputElement)
            return /^(text|search|email|password|url|tel|number)$/.test(field.type) ? field : null;
        return field.isContentEditable || field instanceof HTMLTextAreaElement ? field : null;
    }

    let direct = null, muted = null, previous = null, composing = null;
    function restore() {
        if (!muted) return;
        if (muted.getAttribute('inputmode') === 'none') {
            if (previous === null) muted.removeAttribute('inputmode');
            else muted.setAttribute('inputmode', previous);
        }
        muted = null;
    }
    function mute(field) {
        if (!field || field === muted || field === composing) return;
        restore();
        if (field.getAttribute('inputmode') === 'none') return;
        previous = field.getAttribute('inputmode');
        muted = field;
        field.setAttribute('inputmode', 'none');
    }
    function suspend() {
        direct = null;
        mute(editable(document.activeElement));
    }
    // Keep the field and viewport stable until ST has accepted the message.
    let cancelSend = null;
    const sendTarget = e => e.target?.closest?.('#send_but');
    function keepFocus(e) {
        if (e.isTrusted && e.button === 0 && sendTarget(e) && e.cancelable &&
            document.activeElement?.id === 'send_textarea') e.preventDefault();
    }
    function watchSend() {
        cancelSend?.();
        const field = document.getElementById('send_textarea');
        const ctx = current(), id = chatKey(), chat = ctx?.chat;
        if (!field || !chat || !field.value.trim()) return;
        const start = chat.length, before = field.value;
        const last = document.querySelector('#chat .mes[is_user="true"]:last-child');
        const bus = ctx.eventSource;
        const type = (ctx.event_types || ctx.eventTypes)?.MESSAGE_SENT;
        const listen = type && bus?.on && bus?.off;
        let accepted = false, timer, deadline;
        function clear() {
            clearInterval(timer);
            clearTimeout(deadline);
            if (listen) bus.off(type, sent);
            if (cancelSend === clear) cancelSend = null;
        }
        function check() {
            if (chatKey() !== id || current()?.chat !== chat || !field.isConnected) return clear();
            if (field.value && field.value !== before) return clear();
            const row = document.querySelector('#chat .mes[is_user="true"]:last-child');
            if (!accepted && !chat[start]?.is_user && !(row && row !== last && row.querySelector('.mes_text')?.textContent.trim() === before.trim())) return;
            if (field.value || composing === field) return;
            clear();
            drafts.delete(id);
            if (!window.__sucerryKeyboardGuard?.closeOnSend) return;
            direct = null;
            if (document.activeElement === field) field.blur();
        }
        function sent(index) {
            if (index >= start && chat[index]?.is_user) accepted = true;
        }
        cancelSend = clear;
        if (listen) bus.on(type, sent);
        timer = setInterval(check, 65);
        deadline = setTimeout(clear, 15000);
    }
    function interact(e) {
        if (!e.isTrusted) return;

        if (sendTarget(e)) {
            if (e.type === 'click') watchSend();
            return;
        }
        cancelSend?.();
        const field = editable(e.target);
        if (field) {
            direct = field;
            restore();
        } else if (e.type === 'click') {
            // Let the target receive its click before changing the IME.
            if (document.activeElement !== direct) direct = null;
        }
    }
    function focused(e) {
        const field = editable(e.target);
        if (!field || field === direct) return;
        direct = null;
        mute(field);
    }
    function leave(e) {
        if (e.target === composing) composing = null;
        if (e.target === direct) direct = null;
        if (e.target === muted && document.activeElement !== muted) restore();
    }
    function key(e) {
        if (e.isTrusted && e.key === 'Enter' && !e.isComposing && !e.shiftKey &&
            e.target?.id === 'send_textarea') watchSend();
        if (e.isTrusted && !e.isComposing && ['Tab','Escape','GoBack'].includes(e.key)) suspend();
    }
    function start(e) {
        composing = editable(e.target);
        typing(e);
    }
    function end(e) {
        composing = null;
        // Completing a Hangul syllable must never close the keyboard.
    }
    // Cover taps landing on the page as the soft keyboard retreats.
    let lastInput = -Infinity, blockUntil = -Infinity;
    const viewport = window.visualViewport || window;
    const height = () => viewport.height || window.innerHeight;
    let previousHeight = height();
    function resized() {
        const next = height(), now = performance.now();
        if (next > previousHeight && now - lastInput < 900) blockUntil = now + 300;
        previousHeight = next;
    }
    function shield(e) {
        if (!e.isTrusted || performance.now() >= blockUntil ||
            (e.type === 'click' && !e.detail) || editable(e.target)) return;
        if (e.cancelable) e.preventDefault();
        e.stopImmediatePropagation();
    }
    const taps = ['pointerdown','pointerup','touchstart','touchend','mousedown','mouseup','click'];
    for (const name of taps) window.addEventListener(name, shield, {capture:true, passive:false});
    viewport.addEventListener('resize', resized);

    // One volatile backup per chat object. Never auto-insert or send text.
    const drafts = new Map();
    const current = () => window.SillyTavern?.getContext?.();
    function chatKey() {
        const ctx = current();
        const id = ctx?.getCurrentChatId?.() ?? ctx?.chatId;
        if (!id || (ctx.groupId == null && ctx.characterId == null)) return null;
        return JSON.stringify([ctx.groupId,ctx.characterId,id]);
    }
    function recover() {
        const field = document.getElementById('send_textarea');
        const draft = drafts.get(chatKey());
        if (!field || field.value || !draft || composing) return false;
        field.value = draft;
        field.dispatchEvent(new Event('input', {bubbles:true}));
        return true;
    }
    function typing(e) {
        const field = e.target;
        if (field.id !== 'send_textarea') return;
        if (e.isTrusted) {
            lastInput = performance.now();
            direct = field;
            cancelSend?.();
            const chat = chatKey();
            if (chat && e.type === 'input') {
                if (field.value) {
                    drafts.set(chat, field.value);
                    if (drafts.size > 8) drafts.delete(drafts.keys().next().value);
                } else if (!e.isComposing && e.inputType?.startsWith('delete')) drafts.delete(chat);
            }
        }
    }
    document.addEventListener('input', typing, true);
    function visibility() { if (document.hidden) suspend(); }
    document.addEventListener("mousedown", keepFocus, true);
    const hooks = {[window.PointerEvent?'pointerdown':'touchstart']:interact, click:interact,
        focus:focused, blur:leave, keydown:key, visibilitychange:visibility,
        compositionstart:start, compositionend:end};
    for (const [name,fn] of Object.entries(hooks))
        document.addEventListener(name,fn,{capture:true,passive:true});
    const navigation = ['blur','pagehide','popstate','hashchange'];
    for (const name of navigation) window.addEventListener(name,suspend);
    window.__sucerryKeyboardGuard = {
        suspend, recover, closeOnSend:true,
        dispose() {
            cancelSend?.();
            drafts.clear();
            document.removeEventListener('input', typing, true);
            viewport.removeEventListener('resize', resized);
            for (const name of taps) window.removeEventListener(name, shield, true);
            document.removeEventListener("mousedown", keepFocus, true);
            for (const [name,fn] of Object.entries(hooks)) document.removeEventListener(name,fn,true);
            for (const name of navigation) window.removeEventListener(name,suspend);
            restore();
            delete window.__sucerryKeyboardGuard;
        }
    };
})()

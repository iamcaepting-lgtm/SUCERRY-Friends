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

    // Change the soft keyboard hint only. Never blur, replace focus(), time a tap,
    // or infer keyboard state from screen size.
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
    function interact(e) {
        if (!e.isTrusted) return;
        const field = editable(e.target);
        if (field) {
            direct = field;
            restore();
        } else if (e.type === 'click' || e.target.closest?.(
            'button,a,[role="tab"],[role="button"],.drawer-toggle,.menu_button,#send_but,.mes_edit'
        )) suspend();
        else direct = null;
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
        if (e.isTrusted && !e.isComposing && ['Tab','Escape','GoBack'].includes(e.key)) suspend();
    }
    function start(e) { composing = editable(e.target); }
    function end(e) {
        composing = null;
        if (!direct && e.target === document.activeElement) mute(editable(e.target));
    }
    function visibility() { if (document.hidden) suspend(); }
    const hooks = {pointerdown:interact, touchstart:interact, click:interact,
        focus:focused, blur:leave, keydown:key, visibilitychange:visibility,
        compositionstart:start, compositionend:end};
    for (const [name,fn] of Object.entries(hooks))
        document.addEventListener(name,fn,{capture:true,passive:true});
    const navigation = ['blur','pagehide','popstate','hashchange'];
    for (const name of navigation) window.addEventListener(name,suspend);
    window.__sucerryKeyboardGuard = {
        suspend,
        dispose() {
            for (const [name,fn] of Object.entries(hooks)) document.removeEventListener(name,fn,true);
            for (const name of navigation) window.removeEventListener(name,suspend);
            restore();
            delete window.__sucerryKeyboardGuard;
        }
    };
})()

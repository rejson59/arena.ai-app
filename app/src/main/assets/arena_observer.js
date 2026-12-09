/*
 * Arena Pilot — observer injected into the arena.ai WebView.
 *
 * Design goals (in order): never break the host page, never flood the bridge,
 * degrade gracefully when Arena changes its markup.
 *
 * Layer 1: known status phrases (Arena itself uses e.g. "Running bash",
 *          "Searching the web", "Reading a web page", "Session complete").
 * Layer 2: semantic elements (data-testid, role=status, class hints).
 * Layer 3: raw visible text, parsed into short lines for the Kotlin parser.
 *
 * The bridge object is injected by Kotlin as window.ArenaPilot.
 */
(function () {
    'use strict';

    var VERSION = 4;
    if (window.__ArenaPilot && window.__ArenaPilot.version === VERSION) {
        try { window.ArenaPilot.heartbeat(); } catch (e) {}
        return;
    }

    var seen = Object.create(null);
    var seenCount = 0;
    var lastTitle = '';
    var scanTimer = null;
    var state = window.__ArenaPilot = {
        version: VERSION,
        lastEventAt: Date.now(),
        emitted: 0,
        duplicates: 0,
        lastError: ''
    };

    function bridge() { return window.ArenaPilot; }
    function safely(fn) { try { fn(); } catch (e) { state.lastError = String(e); } }

    function emit(type, title, detail, extra) {
        if (!title) return;
        var key = type + '|' + title + '|' + String(detail || '').slice(0, 140);
        if (seen[key]) { state.duplicates++; return; }
        seen[key] = 1;
        seenCount++;
        if (seenCount > 600) { seen = Object.create(null); seenCount = 0; }

        var payload = {
            type: type,
            title: title,
            detail: String(detail || '').slice(0, 800),
            sessionId: location.pathname + location.search,
            source: 'webview',
            version: VERSION,
            ts: Date.now()
        };
        if (extra) {
            for (var k in extra) {
                if (Object.prototype.hasOwnProperty.call(extra, k)) payload[k] = extra[k];
            }
        }
        safely(function () {
            if (!bridge()) return;
            bridge().onEvent(JSON.stringify(payload));
            state.lastEventAt = Date.now();
            state.emitted++;
        });
    }

    var PATTERNS = [
        [/session complete|task (?:is )?complete|finished successfully|all steps? (?:done|complete)/i, 'RESULT', 'Session complete'],
        [/waiting for (?:your|the user)|needs? (?:your|more) (?:input|information)|clarif|please confirm/i, 'QUESTION', 'Agent czeka na odpowiedź'],
        [/running bash|executing command|running command|shell command|\$ npm |\$ git /i, 'BASH', 'Running bash'],
        [/searching the web|web search|searching for/i, 'SEARCH', 'Searching the web'],
        [/reading a web page|opening (?:a )?(?:page|link)|browsing/i, 'TOOL', 'Reading a web page'],
        [/generating (?:an? )?image|image generation|creating (?:an? )?image/i, 'IMAGE', 'Generowanie obrazu'],
        [/writing (?:a )?file|editing file|file written|creating file|updated .+\.(ts|js|jsx|kt|py|html|css|md|json)/i, 'FILE', 'Zapis pliku'],
        [/planning|created a plan|step \d+ of \d+|working on step/i, 'PLAN', 'Plan zadania'],
        [/pull request|created a commit|pushed (?:changes|to)|view diff/i, 'RESULT', 'Zmiany w kodzie'],
        [/error|failed|exception|timed out|could not|unable to/i, 'ERROR', 'Błąd w sesji']
    ];

    function sessionId() { return location.pathname + location.search; }

    function scanLines(text, limit) {
        if (!text) return 0;
        var lines = text.split('\n');
        var start = Math.max(0, lines.length - 80);
        var emitted = 0;
        for (var i = start; i < lines.length && emitted < limit; i++) {
            var line = lines[i].trim().replace(/\s+/g, ' ');
            if (line.length < 4 || line.length > 240) continue;
            for (var p = 0; p < PATTERNS.length; p++) {
                if (PATTERNS[p][0].test(line)) {
                    emit(PATTERNS[p][2], PATTERNS[p][1], line);
                    emitted++;
                    break;
                }
            }
        }
        return emitted;
    }

    function scan() {
        safely(function () {
            if (document.title && document.title !== lastTitle) {
                lastTitle = document.title;
                emit('STATUS', 'Tytuł sesji', document.title);
            }

            var limit = 6;
            var selectors = '[role="status"], [data-testid], [class*="status"], [class*="tool"], [class*="step"], [class*="activity"]';
            var nodes = document.querySelectorAll(selectors);
            var combined = '';
            for (var i = 0; i < nodes.length && i < 60; i++) {
                var t = (nodes[i].innerText || nodes[i].textContent || '').trim();
                if (t && t.length < 400) combined += t + '\n';
            }
            var used = scanLines(combined, limit);
            if (used === 0) {
                var body = document.body ? document.body.innerText : '';
                scanLines(body.slice(-6000), limit);
            }
        });
    }

    function scheduleScan() {
        if (scanTimer) clearTimeout(scanTimer);
        scanTimer = setTimeout(function () { scanTimer = null; scan(); }, 900);
    }

    safely(function () {
        if (document.body) {
            var mo = new MutationObserver(function () { scheduleScan(); });
            mo.observe(document.body, { childList: true, subtree: true, characterData: true });
        }
        document.addEventListener('visibilitychange', scheduleScan);
        window.addEventListener('load', scheduleScan);
        setInterval(function () {
            safely(function () { if (bridge()) bridge().heartbeat(); });
        }, 5000);
        setInterval(scan, 12000);
    });

    /*
     * Best-effort remote reply. Returns a short status string to Kotlin via
     * evaluateJavascript's ValueCallback. Never throws into the host page.
     */
    window.__ArenaPilotReply = function (text) {
        try {
            if (!text) return 'EMPTY';
            var candidates = document.querySelectorAll('textarea, [contenteditable="true"], input[type="text"]');
            var el = null;
            for (var i = candidates.length - 1; i >= 0; i--) {
                var r = candidates[i].getBoundingClientRect();
                if (r.width > 80 && r.height > 12) { el = candidates[i]; break; }
            }
            if (!el) return 'NO_INPUT';

            el.focus();
            if (el.isContentEditable) {
                el.textContent = text;
                el.dispatchEvent(new InputEvent('input', { bubbles: true, data: text }));
            } else {
                var proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype
                    : el.tagName === 'INPUT' ? window.HTMLInputElement.prototype
                        : window.HTMLElement.prototype;
                var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                if (desc && desc.set) desc.set.call(el, text);
                else el.value = text;
                el.dispatchEvent(new Event('input', { bubbles: true }));
            }

            var buttons = document.querySelectorAll('button');
            for (var b = buttons.length - 1; b >= 0; b--) {
                var label = (buttons[b].getAttribute('aria-label') || '') + ' ' +
                    (buttons[b].getAttribute('data-testid') || '') + ' ' +
                    (buttons[b].textContent || '');
                if (/send|submit|wyślij|wyslij/i.test(label) && !buttons[b].disabled) {
                    buttons[b].click();
                    return 'SENT';
                }
            }
            el.dispatchEvent(new KeyboardEvent('keydown', {
                key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true
            }));
            return 'ENTER';
        } catch (e) {
            state.lastError = String(e);
            return 'ERROR: ' + String(e);
        }
    };

    emit('STATUS', 'Observer connected', 'Arena Pilot v' + VERSION + ' · ' + location.host, {
        sessionId: sessionId()
    });
    scheduleScan();
})();

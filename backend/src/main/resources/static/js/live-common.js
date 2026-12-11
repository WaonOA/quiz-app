// Shared Live-mode helpers: STOMP connection with auto-reconnect, connection indicator, screens,
// server-synchronised countdown, leaderboard / podium rendering. All text is set via textContent.
window.LiveCommon = (function () {

    // ---------------------------------------------------------------- DOM helpers
    function el(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined && text !== null) node.textContent = text;
        return node;
    }

    function showScreen(app, name) {
        app.querySelectorAll('[data-screen]').forEach(screen => {
            screen.classList.toggle('hidden', screen.dataset.screen !== name);
        });
    }

    let toastTimer = null;
    function toast(message, kind) {
        const box = document.getElementById('toast');
        if (!box) return;
        box.textContent = message;
        box.className = 'toast' + (kind === 'error' ? ' toast-error' : '');
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => box.classList.add('hidden'), 4000);
    }

    function setConnection(state) {
        const box = document.getElementById('conn');
        if (!box) return;
        box.dataset.state = state;
        box.querySelector('.conn-text').textContent =
            t(state === 'connected' ? 'live.js.connected' : state === 'reconnecting' ? 'live.js.reconnecting' : 'live.js.connecting');
    }

    // ---------------------------------------------------------------- connection
    /**
     * Connects to /ws with SockJS + STOMP. The CSRF token goes into the CONNECT headers.
     * {@code subscriptions}: destination → handler(parsedJson). {@code onConnect} runs after every (re)connect,
     * which is where pages send /sync or /join to get the current state.
     */
    function connect(app, subscriptions, onConnect) {
        const headers = {};
        headers[app.dataset.csrfHeader] = app.dataset.csrfToken;
        const client = new StompJs.Client({
            webSocketFactory: () => new SockJS(app.dataset.wsUrl),
            connectHeaders: headers,
            reconnectDelay: 2000,
            heartbeatIncoming: 0,
            heartbeatOutgoing: 0,
            debug: () => {}
        });
        client.onConnect = () => {
            setConnection('connected');
            Object.entries(subscriptions).forEach(([destination, handler]) => {
                client.subscribe(destination, message => {
                    try {
                        handler(JSON.parse(message.body));
                    } catch (e) {
                        console.error('Live message handler failed', destination, e);
                    }
                });
            });
            onConnect();
        };
        client.onWebSocketClose = () => setConnection('reconnecting');
        client.onStompError = frame => {
            setConnection('reconnecting');
            console.warn('STOMP error', frame.headers && frame.headers.message);
        };
        client.activate();
        setConnection('connecting');

        return {
            send(destination, body) {
                if (!client.connected) {
                    toast(t('live.js.notConnected'), 'error');
                    return false;
                }
                client.publish({destination: destination, body: JSON.stringify(body || {})});
                return true;
            }
        };
    }

    // ---------------------------------------------------------------- timer
    /**
     * Countdown for a QuestionMessage. Uses the server's start time and the server clock at send time,
     * so a wrong client clock does not matter. Returns a function that stops the countdown.
     */
    function countdown(question, onTick, onDone) {
        const totalMs = question.timeLimitSeconds * 1000;
        const remainingMs = question.serverStartTime + totalMs - question.serverNow;
        const deadline = performance.now() + remainingMs;
        let done = false;
        function tick() {
            const left = Math.max(0, deadline - performance.now());
            onTick(left, totalMs);
            if (left <= 0 && !done) {
                done = true;
                clearInterval(handle);
                if (onDone) onDone();
            }
        }
        const handle = setInterval(tick, 100);
        tick();
        return () => clearInterval(handle);
    }

    function formatSeconds(ms) {
        const s = Math.ceil(ms / 1000);
        return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
    }

    // ---------------------------------------------------------------- leaderboard
    /**
     * Renders leaderboard entries; rows that changed place slide from their previous position
     * (previous place = place + change, sent by the server) using a CSS transform transition.
     */
    function renderLeaderboard(list, entries, highlightName) {
        list.textContent = '';
        entries.forEach(entry => {
            const li = el('li', 'board-row');
            if (highlightName && entry.nickname === highlightName) li.classList.add('me');
            li.appendChild(el('span', 'place' + (entry.place <= 3 ? ' top' : ''), entry.place));
            li.appendChild(el('span', 'board-name', entry.nickname));
            if (entry.change > 0) li.appendChild(el('span', 'board-change up', '▲' + entry.change));
            else if (entry.change < 0) li.appendChild(el('span', 'board-change down', '▼' + (-entry.change)));
            li.appendChild(el('span', 'board-score', entry.score));
            list.appendChild(li);

            if (entry.change !== 0) {
                li.style.transition = 'none';
                li.style.transform = 'translateY(calc(' + entry.change + ' * (100% + 6px)))';
            }
        });
        // Next frames: let the rows slide into their new places.
        requestAnimationFrame(() => requestAnimationFrame(() => {
            list.querySelectorAll('.board-row').forEach(li => {
                li.style.transition = '';
                li.style.transform = '';
            });
        }));
    }

    function renderPodium(container, entries) {
        container.textContent = '';
        const order = [1, 0, 2]; // 2nd, 1st, 3rd
        order.forEach(i => {
            const entry = entries[i];
            if (!entry) return;
            const column = el('div', 'podium-col podium-' + (i + 1));
            column.appendChild(el('div', 'podium-name', entry.nickname));
            column.appendChild(el('div', 'podium-score', tp('plural.points', entry.score)));
            const block = el('div', 'podium-block', String(i + 1));
            column.appendChild(block);
            container.appendChild(column);
        });
    }

    /** Text of an option: True/False answers are system texts, shown in the viewer's language. */
    function optionText(question, option) {
        if (question && question.type === 'TRUE_FALSE') {
            return t(option.letter === 'A' ? 'common.answer.true' : 'common.answer.false');
        }
        return option.text;
    }

    function counter(question) {
        return t('quiz.take.questionOf', question.index + 1, question.total);
    }

    /** Server errors arrive as message keys ({code: 'live.error.timeUp'}). */
    function errorText(error) {
        return t(error && error.code ? error.code : 'live.error.generic');
    }

    return {el, showScreen, toast, connect, countdown, formatSeconds, renderLeaderboard, renderPodium,
        optionText, counter, errorText};
})();

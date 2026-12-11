// Host screen: lobby → question → reveal → … → finished. State comes from the server (/sync on every connect),
// so reloading the page returns to the current state of the session.
(function () {
    const app = document.getElementById('live-app');
    if (!app) return;
    const L = window.LiveCommon;
    const id = app.dataset.sessionId;
    const $ = sel => document.getElementById(sel);

    let currentQuestion = null;
    let lastReveal = null;
    let stopTimer = null;

    // ---------------------------------------------------------------- rendering
    function renderLobby(lobby) {
        if (!lobby) return;
        const list = $('player-list');
        const known = new Set(Array.from(list.children).map(li => li.dataset.id));
        list.textContent = '';
        lobby.participants.forEach(p => {
            const li = L.el('li', 'player-chip', p.nickname);
            li.dataset.id = p.id;
            if (!known.has(String(p.id))) li.classList.add('enter');
            list.appendChild(li);
        });
        $('player-count').textContent = lobby.count;
        $('waiting-hint').classList.toggle('hidden', lobby.count > 0);
        $('start-btn').disabled = lobby.count === 0;
    }

    function showQuestion(q) {
        currentQuestion = q;
        L.showScreen(app, 'QUESTION');
        $('q-counter').textContent = L.counter(q);
        $('q-type').textContent = t('enum.questionType.' + q.type);
        $('q-text').textContent = q.text;
        const image = $('q-image');
        if (q.imageUrl) {
            image.src = q.imageUrl;
            image.classList.remove('hidden');
        } else {
            image.removeAttribute('src');
            image.classList.add('hidden');
        }
        const options = $('q-options');
        options.textContent = '';
        options.classList.toggle('tf', q.type === 'TRUE_FALSE');
        q.options.forEach(o => {
            const card = L.el('div', 'live-option');
            if (q.type !== 'TRUE_FALSE') card.appendChild(L.el('span', 'letter', o.letter));
            card.appendChild(L.el('span', 'option-text', L.optionText(q, o)));
            options.appendChild(card);
        });
        $('reveal-btn').disabled = false;
        if (stopTimer) stopTimer();
        stopTimer = L.countdown(q, (left, total) => {
            $('timer-text').textContent = Math.ceil(left / 1000);
            $('timer-fill').style.width = (left / total * 100) + '%';
            $('timer-fill').classList.toggle('warning', left <= 5000);
        });
    }

    function renderProgress(p) {
        if (!p) return;
        $('answered').textContent = p.answered;
        $('answered-total').textContent = p.total;
    }

    function showReveal(r) {
        lastReveal = r;
        if (stopTimer) stopTimer();
        L.showScreen(app, 'REVEAL');
        $('r-counter').textContent = L.counter(r);
        $('r-answered').textContent = r.answered;
        $('r-text').textContent = currentQuestion ? currentQuestion.text : '';

        const bars = $('r-bars');
        bars.textContent = '';
        const counts = new Map(r.distribution.map(d => [d.optionId, d.count]));
        const max = Math.max(1, ...r.distribution.map(d => d.count));
        const options = currentQuestion ? currentQuestion.options : [];
        options.forEach(o => {
            const correct = r.correctOptionIds.includes(o.id);
            const row = L.el('div', 'live-bar-row' + (correct ? ' correct' : ''));
            const label = L.el('div', 'live-bar-label');
            label.appendChild(L.el('span', 'letter', o.letter));
            label.appendChild(L.el('span', 'option-text', L.optionText(currentQuestion, o)));
            if (correct) label.appendChild(L.el('span', 'check', '✓'));
            row.appendChild(label);
            const track = L.el('div', 'live-bar-track');
            const fill = L.el('div', 'live-bar-fill');
            track.appendChild(fill);
            row.appendChild(track);
            const count = counts.get(o.id) || 0;
            row.appendChild(L.el('span', 'live-bar-count', count));
            bars.appendChild(row);
            requestAnimationFrame(() => { fill.style.width = (count / max * 100) + '%'; });
        });

        L.renderLeaderboard($('r-board'), r.leaderboard);
        $('next-btn').textContent = t(r.last ? 'live.js.finish' : 'live.js.nextQuestion');
        $('next-btn').disabled = false;
    }

    function showFinished(f) {
        if (stopTimer) stopTimer();
        L.showScreen(app, 'FINISHED');
        L.renderPodium($('podium'), f.leaderboard);
        L.renderLeaderboard($('final-board'), f.leaderboard.map(e => Object.assign({}, e, {change: 0})));
        $('final-empty').classList.toggle('hidden', f.leaderboard.length > 0);
    }

    function applyState(s) {
        renderLobby(s.lobby);
        if (s.status === 'LOBBY') {
            L.showScreen(app, 'LOBBY');
        } else if (s.status === 'QUESTION') {
            showQuestion(s.question);
            renderProgress(s.progress);
        } else if (s.status === 'REVEAL') {
            currentQuestion = s.question;
            showReveal(s.reveal);
        } else if (s.status === 'FINISHED') {
            showFinished(s.finished);
        }
    }

    // ---------------------------------------------------------------- connection
    const subscriptions = {};
    subscriptions['/topic/live/' + id + '/lobby'] = renderLobby;
    subscriptions['/topic/live/' + id + '/question'] = q => { showQuestion(q); renderProgress({answered: 0, total: $('answered-total').textContent}); };
    subscriptions['/topic/live/' + id + '/progress'] = renderProgress;
    subscriptions['/topic/live/' + id + '/reveal'] = showReveal;
    subscriptions['/topic/live/' + id + '/finished'] = showFinished;
    subscriptions['/user/queue/live/state'] = applyState;
    subscriptions['/user/queue/live/error'] = e => {
        L.toast(L.errorText(e), 'error');
        // Let the host retry whatever failed.
        $('start-btn').disabled = $('player-count').textContent === '0';
        $('reveal-btn').disabled = false;
        $('next-btn').disabled = false;
    };

    const live = L.connect(app, subscriptions, () => live.send('/app/live/' + id + '/sync'));

    // ---------------------------------------------------------------- controls
    $('start-btn').addEventListener('click', () => {
        $('start-btn').disabled = true;
        live.send('/app/live/' + id + '/start');
    });
    $('reveal-btn').addEventListener('click', () => {
        $('reveal-btn').disabled = true;
        live.send('/app/live/' + id + '/reveal');
    });
    $('next-btn').addEventListener('click', () => {
        $('next-btn').disabled = true;
        live.send('/app/live/' + id + (lastReveal && lastReveal.last ? '/finish' : '/next'));
    });
    app.querySelectorAll('.js-end').forEach(button => button.addEventListener('click', () => {
        if (confirm(t('live.js.endConfirm'))) {
            live.send('/app/live/' + id + '/end');
        }
    }));
})();

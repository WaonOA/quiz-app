// Student screen: waiting → question → answered → reveal → … → finished.
// SINGLE / TRUE_FALSE answers are sent on click; MULTIPLE_CHOICE uses checkboxes + Submit.
(function () {
    const app = document.getElementById('live-app');
    if (!app) return;
    const L = window.LiveCommon;
    const id = app.dataset.sessionId;
    const me = app.dataset.me;
    const $ = sel => document.getElementById(sel);

    let question = null;      // current QuestionMessage
    let answered = false;
    let timeUp = false;
    let stopTimer = null;
    let lastReveal = null;
    let selected = new Set();

    // ---------------------------------------------------------------- lobby
    function renderLobby(lobby) {
        if (!lobby) return;
        const list = $('player-list');
        list.textContent = '';
        lobby.participants.forEach(p => {
            const li = L.el('li', 'player-chip' + (p.nickname === me ? ' me' : ''), p.nickname);
            list.appendChild(li);
        });
        $('player-count').textContent = lobby.count;
    }

    // ---------------------------------------------------------------- question
    function showQuestion(q, alreadyAnswered) {
        question = q;
        answered = !!alreadyAnswered;
        timeUp = false;
        selected = new Set();
        L.showScreen(app, 'QUESTION');
        $('q-counter').textContent = L.counter(q);
        $('q-text').textContent = q.text;
        const image = $('q-image');
        if (q.imageUrl) {
            image.src = q.imageUrl;
            image.classList.remove('hidden');
        } else {
            image.removeAttribute('src');
            image.classList.add('hidden');
        }
        const multiple = q.type === 'MULTIPLE_CHOICE';
        $('q-hint').classList.toggle('hidden', !multiple);
        $('submit-btn').classList.toggle('hidden', !multiple);
        $('submit-btn').disabled = true;

        const options = $('q-options');
        options.textContent = '';
        options.classList.toggle('tf', q.type === 'TRUE_FALSE');
        options.classList.toggle('multi', multiple);
        q.options.forEach(o => {
            const button = L.el('button', 'live-choice');
            button.type = 'button';
            button.dataset.id = o.id;
            if (q.type !== 'TRUE_FALSE') button.appendChild(L.el('span', 'letter', o.letter));
            button.appendChild(L.el('span', 'option-text', L.optionText(q, o)));
            button.addEventListener('click', () => choose(o.id, button));
            options.appendChild(button);
        });
        setStatus(answered ? t('live.js.answerReceived') : '');
        lockOptions(answered);

        if (stopTimer) stopTimer();
        stopTimer = L.countdown(q, (left, total) => {
            $('timer-text').textContent = L.formatSeconds(left);
            $('timer').classList.toggle('warning', left <= 5000);
            $('timer-fill').style.width = (left / total * 100) + '%';
            $('timer-fill').classList.toggle('warning', left <= 5000);
        }, () => {
            timeUp = true;
            if (!answered) {
                lockOptions(true);
                setStatus(t('live.js.timeUp'), true);
            }
        });
    }

    function choose(optionId, button) {
        if (answered || timeUp) return;
        if (question.type === 'MULTIPLE_CHOICE') {
            if (selected.has(optionId)) selected.delete(optionId); else selected.add(optionId);
            button.classList.toggle('selected', selected.has(optionId));
            button.setAttribute('aria-pressed', selected.has(optionId));
            $('submit-btn').disabled = selected.size === 0;
            return;
        }
        selected = new Set([optionId]);
        button.classList.add('selected');
        send();
    }

    function send() {
        if (answered || timeUp || selected.size === 0) return;
        if (live.send('/app/live/' + id + '/answer', {questionId: question.questionId, optionIds: Array.from(selected)})) {
            answered = true;
            lockOptions(true);
            setStatus(t('live.js.sending'));
        }
    }

    function lockOptions(locked) {
        $('q-options').querySelectorAll('.live-choice').forEach(b => { b.disabled = locked; });
        $('submit-btn').disabled = locked || selected.size === 0;
    }

    function setStatus(text, error) {
        const box = $('answer-status');
        box.textContent = text;
        box.classList.toggle('hidden', !text);
        box.classList.toggle('error', !!error);
    }

    // ---------------------------------------------------------------- reveal / finish
    function showReveal(r) {
        lastReveal = r;
        if (stopTimer) stopTimer();
        L.showScreen(app, 'REVEAL');
        const texts = question
            ? question.options.filter(o => r.correctOptionIds.includes(o.id))
                .map(o => (question.type === 'TRUE_FALSE' ? '' : o.letter + '. ') + L.optionText(question, o))
            : [];
        $('r-correct').textContent = texts.join(', ') || '–';
        $('r-badge').textContent = '…';
        $('r-badge').className = 'result-badge';
        $('r-points').textContent = '';
    }

    function showPersonal(p) {
        if (!lastReveal) L.showScreen(app, 'REVEAL');
        const badge = $('r-badge');
        if (!p.eligible) {
            badge.textContent = t('live.js.nextIsYours');
            badge.className = 'result-badge';
            $('r-points').textContent = t('live.js.joinedDuring');
        } else if (p.correct) {
            badge.textContent = t('live.js.correctPoints', p.points);
            badge.className = 'result-badge correct';
            $('r-points').textContent = t('live.js.niceAndFast');
        } else {
            badge.textContent = t('live.js.incorrect');
            badge.className = 'result-badge incorrect';
            $('r-points').textContent = t(p.answered ? 'live.js.noPoints' : 'live.js.noAnswer');
        }
        $('r-score').textContent = p.score;
        $('r-place').textContent = p.place > 0 ? t('live.js.placeOf', p.place, p.participants) : '–';
    }

    let finalShown = false;
    function showFinished(f) {
        if (stopTimer) stopTimer();
        L.showScreen(app, 'FINISHED');
        L.renderPodium($('podium'), f.leaderboard);
        if (!finalShown) {
            const mine = f.leaderboard.find(e => e.nickname === me);
            if (mine) showFinal({place: mine.place, score: mine.score, participants: f.leaderboard.length});
        }
    }

    function showFinal(p) {
        finalShown = true;
        L.showScreen(app, 'FINISHED');
        $('f-place').textContent = '#' + p.place;
        $('f-text').textContent = tp('plural.points', p.score) + ' · ' + t('live.js.placeOf', p.place, p.participants);
    }

    function applyState(s) {
        renderLobby(s.lobby);
        if (s.status === 'LOBBY') {
            L.showScreen(app, 'LOBBY');
        } else if (s.status === 'QUESTION') {
            if (s.eligible) showQuestion(s.question, s.answered); else L.showScreen(app, 'LATE');
        } else if (s.status === 'REVEAL') {
            question = s.question;
            showReveal(s.reveal);
            if (s.personal) showPersonal(s.personal);
        } else if (s.status === 'FINISHED') {
            if (s.finished) showFinished(s.finished);
            if (s.personalFinal) showFinal(s.personalFinal);
        }
    }

    // ---------------------------------------------------------------- connection
    const subscriptions = {};
    subscriptions['/topic/live/' + id + '/lobby'] = renderLobby;
    subscriptions['/topic/live/' + id + '/question'] = q => showQuestion(q, false);
    subscriptions['/topic/live/' + id + '/reveal'] = showReveal;
    subscriptions['/topic/live/' + id + '/finished'] = showFinished;
    subscriptions['/user/queue/live/state'] = applyState;
    subscriptions['/user/queue/live/answer-ack'] = ack => {
        if (question && ack.questionId === question.questionId) setStatus('✓ ' + t('live.js.answerReceived'));
    };
    subscriptions['/user/queue/live/result'] = showPersonal;
    subscriptions['/user/queue/live/final'] = showFinal;
    subscriptions['/user/queue/live/error'] = e => {
        L.toast(L.errorText(e), 'error');
        // The answer was not accepted: allow another try unless the time is over.
        if (question && answered && e.code !== 'live.error.alreadyAnswered') {
            answered = false;
            if (!timeUp) {
                lockOptions(false);
                setStatus('');
            } else {
                setStatus(L.errorText(e), true);
            }
        }
    };

    // join is idempotent: on every (re)connect it also sends back the current state.
    const live = L.connect(app, subscriptions, () => live.send('/app/live/' + id + '/join'));

    $('submit-btn').addEventListener('click', send);
})();

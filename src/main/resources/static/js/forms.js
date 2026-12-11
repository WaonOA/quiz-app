// Forms marked .js-once can be submitted only once (no duplicate quizzes / registrations on double click).
// The clicked button shows a spinner; buttons are disabled on the next tick, after the browser has
// collected the form data (so the clicked button's name=value is still sent).
(function () {
    document.querySelectorAll('form.js-once').forEach(form => {
        form.addEventListener('submit', e => {
            if (form.dataset.submitting) {
                e.preventDefault();
                return;
            }
            form.dataset.submitting = 'true';
            const submitter = e.submitter;
            if (submitter) submitter.classList.add('is-loading');
            setTimeout(() => {
                form.querySelectorAll('button[type="submit"], input[type="submit"]').forEach(b => { b.disabled = true; });
            }, 0);
        });
    });
    // Back/forward cache: a restored page must be usable again.
    window.addEventListener('pageshow', e => {
        if (!e.persisted) return;
        document.querySelectorAll('form.js-once').forEach(form => {
            delete form.dataset.submitting;
            form.querySelectorAll('button').forEach(b => { b.disabled = false; b.classList.remove('is-loading'); });
        });
    });
})();

// Per-question countdown. When it reaches 0 the current answer form is submitted as "no answer".
(function () {
    const timer = document.getElementById('timer');
    const form = document.getElementById('answer-form');
    if (!timer || !form) return;
    const valueEl = document.getElementById('timer-value');
    const deadline = Date.now() + (parseInt(timer.dataset.remaining, 10) || 0) * 1000;

    function format(seconds) {
        const m = Math.floor(seconds / 60);
        const s = seconds % 60;
        return m + ':' + String(s).padStart(2, '0');
    }

    function timeUp() {
        if (form.dataset.submitted) return;
        form.dataset.submitted = 'true';
        // Time is over: the answer counts as empty, whatever is selected.
        form.querySelectorAll('input[name="optionId"]').forEach(r => { r.checked = false; });
        document.dispatchEvent(new CustomEvent('quiz:timeout'));
        form.submit();
    }

    function tick() {
        const left = Math.max(0, Math.ceil((deadline - Date.now()) / 1000));
        valueEl.textContent = format(left);
        timer.classList.toggle('warning', left <= 5);
        if (left <= 0) {
            clearInterval(handle);
            timeUp();
        }
    }

    const handle = setInterval(tick, 250);
    tick();
})();

// Option selection (radio for single / true-false, checkboxes for multiple choice),
// "Answer selected" hint, Next enabled only after a choice, Exit confirmation.
(function () {
    const form = document.getElementById('answer-form');
    if (!form) return;
    const next = document.getElementById('next-btn');
    const hint = document.getElementById('answer-hint');
    const inputs = Array.from(form.querySelectorAll('input[name="optionId"]'));
    const multiple = inputs.length > 0 && inputs[0].type === 'checkbox';

    function update() {
        const selected = inputs.filter(i => i.checked).length;
        inputs.forEach(i => i.closest('.radio-option').classList.toggle('selected', i.checked));
        next.disabled = selected === 0 || !!form.dataset.submitted;
        if (selected === 0) {
            hint.textContent = '';
        } else if (multiple) {
            hint.textContent = '✓ ' + t('quiz.take.js.selectedMany', tp('plural.answers', selected));
        } else {
            hint.textContent = '✓ ' + t('quiz.take.js.selected');
        }
    }

    inputs.forEach(i => i.addEventListener('change', update));

    // Keyboard shortcuts: 1–6 or A–F pick (or toggle) an option.
    document.addEventListener('keydown', e => {
        if (e.ctrlKey || e.metaKey || e.altKey || form.dataset.submitted) return;
        if (e.target instanceof HTMLInputElement && e.target.type !== 'radio' && e.target.type !== 'checkbox') return;
        const key = e.key.toLowerCase();
        let index = '123456'.indexOf(key);
        if (index < 0) index = 'abcdef'.indexOf(key);
        if (index >= 0 && inputs[index]) {
            inputs[index].checked = multiple ? !inputs[index].checked : true;
            inputs[index].focus();
            update();
        }
    });

    form.addEventListener('submit', e => {
        if (form.dataset.submitted || !inputs.some(i => i.checked)) {
            e.preventDefault();
            return;
        }
        form.dataset.submitted = 'true';
        next.disabled = true;
    });

    document.addEventListener('quiz:timeout', () => {
        next.disabled = true;
        hint.textContent = t('quiz.take.js.timeUp');
        hint.style.color = 'var(--error)';
    });

    const exitButton = document.getElementById('exit-btn');
    const exitForm = document.getElementById('exit-form');
    exitButton.addEventListener('click', () => {
        if (confirm(t('quiz.take.js.exitConfirm'))) {
            form.dataset.submitted = 'true';
            exitForm.submit();
        }
    });

    update();
})();

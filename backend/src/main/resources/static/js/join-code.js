// 6-cell code input (quiz join code, live PIN): digits only, auto-advance, backspace navigation, paste.
// Markup: <form data-code-form> .code-cell ×6, input.js-code-value (hidden), button.js-code-submit
(function () {
    document.querySelectorAll('form[data-code-form]').forEach(form => {
        const cells = Array.from(form.querySelectorAll('.code-cell'));
        const hidden = form.querySelector('.js-code-value');
        const button = form.querySelector('.js-code-submit');
        if (!cells.length || !hidden) return;

        function sync() {
            const code = cells.map(c => c.value).join('');
            hidden.value = code;
            button.disabled = code.length !== cells.length || /[^0-9]/.test(code);
        }

        function fill(start, digits) {
            digits.split('').forEach((d, k) => {
                if (cells[start + k]) cells[start + k].value = d;
            });
            cells[Math.min(start + digits.length, cells.length - 1)].focus();
            sync();
        }

        cells.forEach((cell, i) => {
            cell.addEventListener('input', () => {
                const digits = cell.value.replace(/[^0-9]/g, '');
                if (!digits) {
                    cell.value = '';
                } else if (digits.length > 1) {
                    fill(i, digits.slice(0, cells.length - i));
                    return;
                } else {
                    cell.value = digits;
                    if (i < cells.length - 1) cells[i + 1].focus();
                }
                sync();
            });

            cell.addEventListener('keydown', e => {
                if (e.key === 'Backspace' && !cell.value && i > 0) {
                    e.preventDefault();
                    cells[i - 1].value = '';
                    cells[i - 1].focus();
                    sync();
                } else if (e.key === 'ArrowLeft' && i > 0) {
                    cells[i - 1].focus();
                } else if (e.key === 'ArrowRight' && i < cells.length - 1) {
                    cells[i + 1].focus();
                } else if (e.key === 'Enter') {
                    e.preventDefault();
                    if (!button.disabled) form.submit();
                }
            });

            cell.addEventListener('paste', e => {
                e.preventDefault();
                const text = (e.clipboardData || window.clipboardData).getData('text');
                const digits = text.replace(/[^0-9]/g, '').slice(0, cells.length);
                if (!digits) return;
                const start = digits.length === cells.length ? 0 : i;
                fill(start, digits.slice(0, cells.length - start));
            });

            cell.addEventListener('focus', () => cell.select());
        });

        sync();
    });
})();

// Score distribution bar chart (pure CSS bars sized from data-value) + auto-submitting filters.
(function () {
    const bars = Array.from(document.querySelectorAll('#score-chart .bar'));
    if (bars.length) {
        const values = bars.map(b => parseInt(b.dataset.value, 10) || 0);
        const max = Math.max(1, ...values);
        requestAnimationFrame(() => {
            bars.forEach((bar, i) => {
                bar.style.height = (values[i] / max * 85) + '%';
                bar.title = tp('plural.attempts', values[i]);
            });
        });
    }

    document.querySelectorAll('.js-autosubmit').forEach(select => {
        select.addEventListener('change', () => select.form.submit());
    });
})();

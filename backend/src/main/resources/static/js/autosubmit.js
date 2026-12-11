// Filters that apply as soon as a select changes.
(function () {
    document.querySelectorAll('.js-autosubmit').forEach(select => {
        select.addEventListener('change', () => select.form.submit());
    });
})();

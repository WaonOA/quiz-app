// Client-side translations. The page puts the messages scripts need into window.I18N (see fragments/layout.html);
// scripts never contain user-visible text themselves.
//   t('live.js.connected')            → "Подключено"
//   t('quiz.take.js.selected', 3)     → fills {0}, {1}, … like Java's MessageFormat
//   tp('plural.answers', 3)           → "3 ответа" (same plural rules as the Java Plural bean)
(function () {
    const messages = window.I18N || {};
    const lang = (document.documentElement.lang || 'ru').toLowerCase();

    function format(pattern, args) {
        return pattern.replace(/\{(\d+)\}/g, (match, i) => (args[i] !== undefined ? String(args[i]) : match));
    }

    function t(key) {
        const pattern = messages[key];
        if (pattern === undefined) {
            console.warn('Missing translation:', key);
            return key;
        }
        return format(pattern, Array.prototype.slice.call(arguments, 1));
    }

    /** "one" | "few" | "many" — Russian has three forms; English and Kazakh use one / many. */
    function pluralForm(n) {
        const abs = Math.abs(n);
        if (lang === 'ru') {
            const mod10 = abs % 10;
            const mod100 = abs % 100;
            if (mod10 === 1 && mod100 !== 11) return 'one';
            if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'few';
            return 'many';
        }
        return abs === 1 ? 'one' : 'many';
    }

    function tp(key, n) {
        return t(key + '.' + pluralForm(n), n);
    }

    window.t = t;
    window.tp = tp;
    window.I18nUtil = {lang: lang, pluralForm: pluralForm};
})();

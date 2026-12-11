// Quiz builder: question types, add/remove questions and answers, image preview.
// Field names (questions[i].options[j].text, ...) are recomputed by reindex() after every change.
(function () {
    const container = document.getElementById('questions');
    const questionTemplate = document.getElementById('question-template');
    const optionTemplate = document.getElementById('option-template');
    const addQuestionButton = document.getElementById('add-question');
    const emptyState = document.getElementById('no-questions');
    const counter = document.getElementById('question-count');
    if (!container || !questionTemplate) return;

    const MIN_OPTIONS = 2;
    const MAX_OPTIONS = 6;
    const DEFAULT_OPTIONS = 4;
    const LETTERS = 'ABCDEF';
    const TRUE_FALSE = [t('common.answer.true'), t('common.answer.false')];
    const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    const IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/gif'];
    const HINTS = {
        SINGLE_CHOICE: t('quiz.builder.js.hintSingle'),
        MULTIPLE_CHOICE: t('quiz.builder.js.hintMultiple'),
        TRUE_FALSE: t('quiz.builder.js.hintTrueFalse')
    };

    const blocks = () => Array.from(container.querySelectorAll('.question-block'));
    const rows = block => Array.from(block.querySelectorAll('.js-option'));
    const typeOf = block => block.querySelector('.js-type').value;

    /** Recomputes every field name so that indexes stay consecutive. */
    function reindex() {
        blocks().forEach((block, i) => {
            const p = 'questions[' + i + ']';
            block.querySelector('.q-number').textContent = i + 1;
            block.querySelectorAll('[data-field]').forEach(el => {
                el.name = p + '.' + el.dataset.field;
            });
            rows(block).forEach((row, j) => {
                const op = p + '.options[' + j + ']';
                row.querySelector('.letter').textContent = LETTERS[j];
                row.querySelector('.js-option-id').name = op + '.id';
                row.querySelector('.js-option-text').name = op + '.text';
                const marker = row.querySelector('.js-marker');
                if (marker.type === 'radio') {
                    marker.name = p + '.correctIndex';
                    marker.value = j;
                } else {
                    marker.name = op + '.correct';
                    marker.value = 'true';
                }
                marker.setAttribute('aria-label', t('quiz.builder.js.correctMarker', LETTERS[j]));
            });
        });
        const count = blocks().length;
        emptyState.classList.toggle('hidden', count > 0);
        counter.textContent = tp('plural.questions', count);
    }

    /** Replaces the correct-answer marker of a row with a radio (single / true-false) or a checkbox (multiple). */
    function setMarker(row, type, checked) {
        const old = row.querySelector('.js-marker');
        const marker = document.createElement('input');
        marker.type = type === 'MULTIPLE_CHOICE' ? 'checkbox' : 'radio';
        marker.className = 'js-marker';
        marker.checked = !!checked;
        if (old) old.replaceWith(marker); else row.prepend(marker);
    }

    function addOption(block, text) {
        const row = optionTemplate.content.firstElementChild.cloneNode(true);
        setMarker(row, typeOf(block), false);
        if (text) row.querySelector('.js-option-text').value = text;
        block.querySelector('.js-options').appendChild(row);
        return row;
    }

    function updateOptionControls(block) {
        const type = typeOf(block);
        const count = rows(block).length;
        const fixed = type === 'TRUE_FALSE';
        block.querySelector('.js-add-option').classList.toggle('hidden', fixed);
        block.querySelector('.js-add-option').disabled = count >= MAX_OPTIONS;
        block.querySelectorAll('.js-remove-option').forEach(b => {
            b.classList.toggle('hidden', fixed);
            b.disabled = count <= MIN_OPTIONS;
        });
        block.querySelector('.js-answers-hint').textContent = HINTS[type] ? '— ' + HINTS[type] : '';
    }

    /** Rebuilds a question block for its (new) type, keeping as much of the input as possible. */
    function applyType(block) {
        const type = typeOf(block);
        const previous = block.dataset.type;
        const options = rows(block);
        const checked = options.map(r => r.querySelector('.js-marker').checked);

        if (type === 'TRUE_FALSE') {
            options.slice(2).forEach(r => r.remove());
            while (rows(block).length < 2) addOption(block);
            const correct = Math.max(0, checked.slice(0, 2).indexOf(true));
            rows(block).forEach((row, j) => {
                const text = row.querySelector('.js-option-text');
                text.value = TRUE_FALSE[j];
                text.readOnly = true;
                setMarker(row, type, j === correct);
            });
        } else {
            let firstChecked = checked.indexOf(true);
            rows(block).forEach((row, j) => {
                const text = row.querySelector('.js-option-text');
                if (previous === 'TRUE_FALSE') {
                    text.readOnly = false;
                    text.value = '';
                }
                const isChecked = type === 'MULTIPLE_CHOICE' ? checked[j] : j === firstChecked;
                setMarker(row, type, isChecked);
            });
            if (previous === 'TRUE_FALSE') {
                while (rows(block).length < DEFAULT_OPTIONS) addOption(block);
            }
        }
        block.dataset.type = type;
        updateOptionControls(block);
        reindex();
    }

    // ---- images ----
    function showImageError(block, message) {
        block.querySelector('.js-image-error').textContent = message || '';
    }

    function onImageSelected(block, input) {
        const file = input.files && input.files[0];
        showImageError(block, '');
        if (!file) return;
        if (!IMAGE_TYPES.includes(file.type)) {
            input.value = '';
            showImageError(block, t('quiz.builder.js.imageType'));
            return;
        }
        if (file.size > MAX_IMAGE_BYTES) {
            input.value = '';
            showImageError(block, t('quiz.builder.js.imageTooLarge', 5));
            return;
        }
        const preview = block.querySelector('.js-image-preview');
        const img = preview.querySelector('img');
        if (img.dataset.objectUrl) URL.revokeObjectURL(img.dataset.objectUrl);
        img.dataset.objectUrl = URL.createObjectURL(file);
        img.src = img.dataset.objectUrl;
        preview.classList.remove('hidden');
        block.querySelector('.js-remove-image').classList.remove('hidden');
        block.querySelector('[data-field="removeImage"]').value = 'false';
    }

    function removeImage(block) {
        const input = block.querySelector('.js-image-input');
        input.value = '';
        const preview = block.querySelector('.js-image-preview');
        const img = preview.querySelector('img');
        if (img.dataset.objectUrl) URL.revokeObjectURL(img.dataset.objectUrl);
        img.removeAttribute('src');
        delete img.dataset.objectUrl;
        preview.classList.add('hidden');
        block.querySelector('.js-remove-image').classList.add('hidden');
        block.querySelector('[data-field="imageUrl"]').value = '';
        block.querySelector('[data-field="removeImage"]').value = 'true';
        showImageError(block, '');
    }

    // ---- events ----
    addQuestionButton.addEventListener('click', () => {
        const block = questionTemplate.content.firstElementChild.cloneNode(true);
        container.appendChild(block);
        for (let j = 0; j < DEFAULT_OPTIONS; j++) addOption(block);
        rows(block)[0].querySelector('.js-marker').checked = true;
        updateOptionControls(block);
        reindex();
        block.scrollIntoView({behavior: 'smooth', block: 'center'});
        block.querySelector('textarea').focus({preventScroll: true});
    });

    container.addEventListener('click', e => {
        const block = e.target.closest('.question-block');
        if (!block) return;

        if (e.target.closest('.js-remove-question')) {
            const hasText = Array.from(block.querySelectorAll('textarea, .js-option-text'))
                .some(el => !el.readOnly && el.value.trim() !== '');
            if (hasText && !confirm(t('quiz.builder.js.removeConfirm'))) return;
            block.remove();
            reindex();
        } else if (e.target.closest('.js-add-option')) {
            if (rows(block).length >= MAX_OPTIONS) return;
            addOption(block).querySelector('.js-option-text').focus();
            updateOptionControls(block);
            reindex();
        } else if (e.target.closest('.js-remove-option')) {
            if (rows(block).length <= MIN_OPTIONS) return;
            const row = e.target.closest('.js-option');
            const wasChecked = row.querySelector('.js-marker').checked;
            row.remove();
            if (wasChecked && typeOf(block) !== 'MULTIPLE_CHOICE') {
                rows(block)[0].querySelector('.js-marker').checked = true;
            }
            updateOptionControls(block);
            reindex();
        } else if (e.target.closest('.js-remove-image')) {
            removeImage(block);
        }
    });

    container.addEventListener('change', e => {
        const block = e.target.closest('.question-block');
        if (!block) return;
        if (e.target.classList.contains('js-type')) applyType(block);
        if (e.target.classList.contains('js-image-input')) onImageSelected(block, e.target);
    });

    blocks().forEach(block => {
        block.dataset.type = typeOf(block);
        updateOptionControls(block);
    });
    reindex();
})();

(function () {
    const container = document.getElementById('violations');
    const addButton = document.getElementById('add-violation');
    const template = document.getElementById('violation-template');
    if (!container || !addButton || !template) return;

    function toggleOtherField(row, select) {
        const kind = select.dataset.otherField;
        const wrapper = row.querySelector('.other-field[data-other-field="' + kind + '"]');
        if (!wrapper) return;

        const show = select.value === select.dataset.otherValue;
        wrapper.classList.toggle('is-visible', show);
        const input = wrapper.querySelector('input[type="text"]');
        if (input) {
            input.disabled = !show;
            if (!show) input.value = '';
        }
    }

    function syncOtherFields(row) {
        row.querySelectorAll('.choice-with-other').forEach(select => toggleOtherField(row, select));
    }

    function reindex() {
        container.querySelectorAll('.violation-row').forEach((row, index) => {
            row.querySelectorAll('[name]').forEach(element => {
                element.name = element.name.replace(/violations\[\d+\]/, 'violations[' + index + ']');
            });
            const label = row.querySelector('.violation-number');
            if (label) label.textContent = String(index + 1);
            const remove = row.querySelector('.remove-violation');
            if (remove) remove.hidden = index === 0;
        });
        syncObservationMirrors();
    }

    function syncObservationMirrors() {
        const source = container.querySelector('.violation-row:first-child');
        if (!source) return;

        const values = {};
        source.querySelectorAll('[data-observation-field]').forEach(field => {
            values[field.dataset.observationField] = field.value;
        });

        container.querySelectorAll('.violation-row:not(:first-child)').forEach(row => {
            row.querySelectorAll('.observation-mirror').forEach(field => {
                const value = values[field.dataset.observationField] || '';
                field.value = value;
                if (field.tagName === 'SELECT') {
                    field.selectedIndex = value ? Array.from(field.options)
                        .findIndex(option => option.value === value) : 0;
                }
            });
        });
    }

    function clearRow(row) {
        row.querySelectorAll('input, textarea, select').forEach(element => {
            if (element.classList.contains('observation-mirror') || element.classList.contains('readonly')) return;
            if (element.readOnly) return;
            if (element.type === 'file') {
                element.value = '';
            } else if (element.tagName === 'SELECT') {
                element.selectedIndex = 0;
            } else if (element.type === 'checkbox' || element.type === 'radio') {
                element.checked = false;
            } else {
                element.value = '';
            }
        });
        row.querySelectorAll('.other-field').forEach(field => field.classList.remove('is-visible'));
        syncOtherFields(row);
    }

    addButton.addEventListener('click', () => {
        const clone = template.content.firstElementChild.cloneNode(true);
        container.appendChild(clone);
        clearRow(clone);
        reindex();
        syncOtherFields(clone);
        syncObservationMirrors();
        clone.querySelector('input, select, textarea')?.focus();
    });

    container.querySelectorAll('.violation-row').forEach(syncOtherFields);
    reindex();

    container.addEventListener('click', event => {
        const button = event.target.closest('.remove-violation');
        if (!button) return;
        if (container.querySelectorAll('.violation-row').length <= 1) {
            return;
        }
        button.closest('.violation-row').remove();
        reindex();
    });

    container.addEventListener('change', event => {
        if (event.target.matches('.choice-with-other')) {
            toggleOtherField(event.target.closest('.violation-row'), event.target);
            return;
        }
        if (event.target.type !== 'file') return;
        addPhotos(event.target);
    });

    // Photographs picked for an observation, kept per input so each one can be removed
    // (and more added) before submitting; the input's own file list is rebuilt from it.
    const picked = new WeakMap();
    const MAX_PHOTOS = 3;

    const MAX_BYTES = 10 * 1024 * 1024;

    function addPhotos(input) {
        const files = picked.get(input) || [];
        const problems = [];
        for (const file of input.files) {
            if (files.some(f => f.name === file.name && f.size === file.size && f.lastModified === file.lastModified)) continue;
            if (!['image/jpeg', 'image/png'].includes(file.type)) {
                problems.push(file.name + ' is not a JPEG or PNG image.');
            } else if (file.size > MAX_BYTES) {
                problems.push(file.name + ' is larger than 10 MB.');
            } else if (files.length >= MAX_PHOTOS) {
                problems.push('An observation may have at most 3 photographs; ' + file.name + ' was not added.');
            } else {
                files.push(file);
            }
        }
        picked.set(input, files);
        syncPhotos(input);
        if (problems.length) notify(input.closest('.images-area'), problems);
    }

    // In-page notice (replaces the browser alert); dismissible and clears itself.
    function notify(area, messages) {
        area.querySelector('.photo-notice')?.remove();
        const notice = document.createElement('div');
        notice.className = 'photo-notice';
        notice.setAttribute('role', 'alert');
        const list = document.createElement('div');
        messages.forEach(message => {
            const line = document.createElement('p');
            line.textContent = message;
            list.append(line);
        });
        const close = document.createElement('button');
        close.type = 'button';
        close.className = 'photo-notice-close';
        close.setAttribute('aria-label', 'Dismiss');
        close.textContent = '\u00d7';
        close.addEventListener('click', () => notice.remove());
        notice.append(list, close);
        area.prepend(notice);
        setTimeout(() => notice.remove(), 8000);
    }

    function syncPhotos(input) {
        const files = picked.get(input) || [];
        const transfer = new DataTransfer();
        files.forEach(file => transfer.items.add(file));
        input.files = transfer.files;

        const area = input.closest('.images-area');
        let list = area.querySelector('.photo-previews');
        if (!list) {
            list = document.createElement('div');
            list.className = 'photo-previews';
            input.closest('label').after(list);
        }
        list.querySelectorAll('img').forEach(img => URL.revokeObjectURL(img.src));
        list.replaceChildren(...files.map((file, index) => {
            const item = document.createElement('figure');
            item.className = 'photo-preview';
            const img = document.createElement('img');
            img.src = URL.createObjectURL(file);
            img.alt = file.name;
            const caption = document.createElement('figcaption');
            caption.textContent = file.name;
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'photo-remove';
            remove.dataset.index = index;
            remove.title = 'Remove this image';
            remove.setAttribute('aria-label', 'Remove ' + file.name);
            remove.textContent = '\u00d7';
            item.append(img, caption, remove);
            return item;
        }));
    }

    container.addEventListener('click', event => {
        const remove = event.target.closest('.photo-remove');
        if (!remove) return;
        const input = remove.closest('.images-area').querySelector('input[type=file]');
        (picked.get(input) || []).splice(Number(remove.dataset.index), 1);
        syncPhotos(input);
    });

    container.addEventListener('input', event => {
        if (event.target.matches('[data-observation-field]:not(.observation-mirror)')) {
            syncObservationMirrors();
        }
    });

    const project = document.getElementById('project');
    const manager = document.getElementById('manager');
    if (project && manager) {
        const updateManager = () => {
            const selected = project.options[project.selectedIndex];
            manager.value = selected ? (selected.dataset.manager || '') : '';
        };
        project.addEventListener('change', updateManager);
        updateManager();
    }
})();
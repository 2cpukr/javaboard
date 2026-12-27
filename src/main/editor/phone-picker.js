// The admin screen's choice of the editor tools a phone shows first (templates/admin/editor.html, #phone-tools-form): the
// tools are dragged or moved with buttons, the row they make is shown beside them, and the form saves their order.
import { icon, marksOf } from './icons.js';

const form = document.querySelector('#phone-tools-form');
const first = form.querySelector('.phone-first');
const rest = form.querySelector('.phone-rest');
const preview = form.querySelector('.phone-preview-row');

/** Every allowed feature in the screen's order, with its label. */
const order = [...document.querySelectorAll('.feature-row input[name=allowed]')].map((box) => box.value);
const labels = new Map([...form.querySelectorAll('[data-key]')].map((item) => [item.dataset.key, item.textContent.trim()]));
const chosen = [...first.children].map((item) => item.dataset.key);

function part(className, ...content) {
    const element = document.createElement('span');
    element.className = className;
    element.append(...content);
    return element;
}

function button(className, name, run, ...content) {
    const element = document.createElement('button');
    element.type = 'button';
    element.className = className;
    if (name) element.setAttribute('aria-label', name);
    element.append(...content);
    element.addEventListener('click', run);
    return element;
}

/** The mark that stands for a feature with several buttons. */
const markOf = (key) => part('phone-tool-mark', ...marksOf(key).slice(0, 1));

function row(key, index) {
    const label = labels.get(key);
    const item = document.createElement('li');
    item.dataset.key = key;
    const move = (step, name, what) => {
        const element = button('phone-tool-' + name, `${label} ${what}`, () => {
            chosen.splice(index, 1);
            chosen.splice(index + step, 0, key);
            draw();
            // The same button again, or the other one at the end of the list.
            const moved = first.children[index + step];
            (moved.querySelector(`.phone-tool-${name}:enabled`) || moved.querySelector('button:enabled')).focus();
        }, icon(name));
        element.disabled = !(index + step in chosen);
        return element;
    };
    item.append(part('phone-tool-grip', '⋮⋮'), markOf(key), part('phone-tool-label', label), move(-1, 'up', '앞으로'), move(1, 'down', '뒤로'),
        button('phone-tool-remove', `${label} 더보기로 옮기기`, () => {
            chosen.splice(index, 1);
            draw();
            rest.querySelector(`[data-key="${key}"] button`).focus();
        }, icon('remove')));
    item.firstChild.setAttribute('aria-hidden', 'true');
    return item;
}

function chip(key) {
    const item = document.createElement('li');
    item.dataset.key = key;
    item.append(button('phone-tool-add', '', () => {
        chosen.push(key);
        draw();
        first.lastElementChild.querySelector('.phone-tool-remove').focus();
    }, markOf(key), labels.get(key)));
    return item;
}

function draw() {
    first.replaceChildren(...chosen.map(row));
    rest.replaceChildren(...order.filter((key) => labels.has(key) && !chosen.includes(key)).map(chip));
    const shown = chosen.flatMap(marksOf).map((shape) => part('', shape));
    const undo = part('phone-preview-undo', icon('undo'));
    preview.replaceChildren(...shown, undo, part('phone-preview-more', icon('more')));
    // As phone-tools.js does on the phone.
    while (shown.length && preview.scrollWidth > preview.clientWidth) shown.pop().remove();
}

// Dragging: the tool takes the place of the row the pointer is over; with a finger, by its grip.
first.addEventListener('pointerdown', (event) => {
    const item = event.target.closest('li');
    const held = event.pointerType === 'mouse' ? !event.target.closest('button') : event.target.closest('.phone-tool-grip');
    if (!item || !held || event.button !== 0) return;
    event.preventDefault();
    const { key } = item.dataset;
    const listening = new AbortController();
    const { signal } = listening;
    const mark = () => first.querySelector(`[data-key="${key}"]`).classList.add('is-dragged');
    mark();
    window.addEventListener('pointermove', (moved) => {
        const over = [...first.children].findIndex((other) => {
            const at = other.getBoundingClientRect();
            return moved.clientY >= at.top && moved.clientY <= at.bottom;
        });
        if (over < 0 || chosen[over] === key) return;
        chosen.splice(chosen.indexOf(key), 1);
        chosen.splice(over, 0, key);
        draw();
        mark();
    }, { signal });
    for (const type of ['pointerup', 'pointercancel']) {
        window.addEventListener(type, () => {
            listening.abort();
            draw();
        }, { signal });
    }
});

draw();
window.adminApi.saveForm(form, {
    errors: document.querySelector('#phone-tools-errors'),
    labels: { tools: '먼저 보일 단추' },
    send: () => window.adminApi.client('../api/admin/editor')('phone-tools', { method: 'PUT', json: { tools: chosen } }),
    done: '휴대폰에서 먼저 보일 단추를 저장했습니다.',
});

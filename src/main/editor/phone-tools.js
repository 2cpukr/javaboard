// The tools on a phone, in the browser and in the app: one row with those the administrators chose (site setting
// editor.phone_tools) in their order, undo, and "더보기" that opens all the others below. Only the buttons move: what a
// text may hold is the same as on a computer, so a table made there stays when the post is edited on a phone.
import { icon } from './icons.js';

/** A narrow window, or a phone lying on its side. */
const PHONE = '(max-width: 639px), (max-height: 500px) and (pointer: coarse)';

/**
 * Lays the toolbar out and keeps it so when the window changes.
 *
 * @param first the keys of the tools to stand in the row; the last of them go behind "더보기" when it is too narrow
 * @return marks "더보기" as switched on while one of the tools behind it is
 */
export function phoneTools(tools, toolbar, first) {
    const all = [...toolbar.children];
    const undo = all.find((element) => element.dataset.tool === 'undo');
    const phone = window.matchMedia(PHONE);

    const panel = document.createElement('div');
    panel.className = 'rich-more';
    panel.setAttribute('role', 'group');
    panel.setAttribute('aria-label', '더보기');
    panel.hidden = true;
    const more = document.createElement('button');
    more.type = 'button';
    more.className = 'rich-tool';
    more.title = '더보기';
    more.setAttribute('aria-label', '더보기');
    more.setAttribute('aria-expanded', 'false');
    more.append(icon('more'));

    function open(shown) {
        panel.hidden = !shown;
        more.setAttribute('aria-expanded', String(shown));
    }
    // The cursor, and a phone's keyboard, stay in the text.
    more.addEventListener('mousedown', (event) => event.preventDefault());
    more.addEventListener('click', () => open(panel.hidden));
    // Before the tool does its work, so a box it opens finds its place without the panel.
    panel.addEventListener('click', (event) => {
        if (event.target.closest('button')) open(false);
    }, true);
    panel.addEventListener('change', () => open(false));
    document.addEventListener('pointerdown', (event) => {
        if (!panel.contains(event.target) && !more.contains(event.target)) open(false);
    }, true);
    document.addEventListener('keydown', (event) => {
        if (event.key !== 'Escape' || panel.hidden) return;
        const inside = panel.contains(document.activeElement);
        open(false);
        if (inside) more.focus();
    });

    // The list of colors as a mark like the others: the list itself lies over it, not seen.
    const colors = document.createElement('span');
    colors.className = 'rich-tool rich-color-mark';
    colors.append(icon('color'));
    const small = (element) => {
        if (!element.matches('select')) return element;
        colors.append(element);
        return colors;
    };

    let width = null;
    function place() {
        const now = phone.matches ? toolbar.clientWidth : null;
        toolbar.classList.toggle('is-phone', phone.matches);
        if (now === width) return;
        width = now;
        open(false);
        if (!phone.matches) {
            toolbar.replaceChildren(...all);
            panel.remove();
            return;
        }
        const row = first.flatMap((key) => all.filter((element) => element.dataset.tool === key));
        toolbar.replaceChildren(...row.map(small), undo, more);
        while (row.length && toolbar.scrollWidth > toolbar.clientWidth) {
            toolbar.children[row.length - 1].remove();
            row.pop();
        }
        panel.replaceChildren(...all.filter((element) => element !== undo && !row.includes(element)).map(small));
        tools.append(panel);
    }
    // Also when the editor shows for the first time.
    new ResizeObserver(place).observe(toolbar);
    phone.addEventListener('change', place);

    return () => more.setAttribute('aria-pressed', String(Boolean(panel.querySelector('[aria-pressed="true"]'))));
}

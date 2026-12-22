// The admin menu (admin/layout.html) scrolls inside the sidebar; when the current page's item is out of sight there,
// bring it into view without moving the page itself. On phones the menu is folded behind the header's 메뉴 button.
(function () {
    'use strict';

    function reveal() {
        var active = document.querySelector('aside.sidebar a.active');
        if (!active) {
            return;
        }
        var item = active.getBoundingClientRect();
        var box = document.querySelector('aside.sidebar');
        var area = box.getBoundingClientRect();
        if (box.scrollHeight > box.clientHeight && (item.top < area.top || item.bottom > area.bottom)) {
            box.scrollTop += item.top - area.top - (box.clientHeight - item.height) / 2;
        }
    }

    // Only the "hidden" class changes, so a menu closed on a phone still shows once the window is wide (md:block).
    function foldable() {
        var toggle = document.getElementById('admin-menu-toggle');
        var menu = document.getElementById('admin-menu');
        function show(open) {
            menu.classList.toggle('hidden', !open);
            toggle.setAttribute('aria-expanded', String(open));
            if (open) {
                reveal();
            }
        }
        toggle.addEventListener('click', function () {
            show(toggle.getAttribute('aria-expanded') !== 'true');
        });
        document.addEventListener('keydown', function (event) {
            if (event.key === 'Escape' && toggle.getAttribute('aria-expanded') === 'true') {
                show(false);
                toggle.focus();
            }
        });
    }

    function start() {
        reveal();
        foldable();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', start);
    } else {
        start();
    }
})();

// The admin menu (admin/layout.html) scrolls inside the sidebar on wide screens and sideways on phones; when the
// current page's item is out of sight there, bring it into view without moving the page itself.
(function () {
    'use strict';

    function reveal() {
        var active = document.querySelector('aside.sidebar a.active');
        if (!active) {
            return;
        }
        var item = active.getBoundingClientRect();
        [document.querySelector('aside.sidebar'), document.querySelector('aside.sidebar ul')].forEach(function (box) {
            if (!box) {
                return;
            }
            var area = box.getBoundingClientRect();
            if (box.scrollHeight > box.clientHeight && (item.top < area.top || item.bottom > area.bottom)) {
                box.scrollTop += item.top - area.top - (box.clientHeight - item.height) / 2;
            }
            if (box.scrollWidth > box.clientWidth && (item.left < area.left || item.right > area.right)) {
                box.scrollLeft += item.left - area.left - (box.clientWidth - item.width) / 2;
            }
        });
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', reveal);
    } else {
        reveal();
    }
})();

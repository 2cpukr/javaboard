// The admin menu (admin/layout.html) scrolls inside the sidebar; when the current page's item is out of sight there,
// bring it into view without moving the page itself. On phones the menu is folded behind the header's 메뉴 button.
// A long menu shows only its group names (admin/nav.html :: group): a press opens or closes one, and the field above
// finds menus by name in every group. Every page starts with the current page's group open; nothing is remembered.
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
        var finder = document.getElementById('admin-menu-finder');
        if (box.scrollHeight > box.clientHeight && (item.top < area.top + (finder ? finder.offsetHeight : 0) || item.bottom > area.bottom)) {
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

    var nav = document.querySelector('#admin-menu nav');
    var search = document.getElementById('admin-menu-search');

    // The entries from a group's name to the next one.
    function entriesOf(group) {
        var entries = [];
        for (var next = group.nextElementSibling; next && !next.classList.contains('nav-group'); next = next.nextElementSibling) {
            entries.push(next);
        }
        return entries;
    }

    function groups() {
        return Array.from(nav.querySelectorAll('.nav-group'));
    }

    function nameOf(group) {
        return group.querySelector('.group-name').textContent.trim();
    }

    function setOpen(group, open) {
        group.querySelector('button').setAttribute('aria-expanded', String(open));
        entriesOf(group).forEach(function (entry) {
            entry.classList.toggle('hidden', !open);
        });
    }

    function isOpen(group) {
        return group.querySelector('button').getAttribute('aria-expanded') === 'true';
    }

    function press(event) {
        var button = event.target.closest('.nav-group button');
        if (!button) {
            return;
        }
        var group = button.closest('.nav-group');
        setOpen(group, !isOpen(group));
        if (isOpen(group)) {
            // A group near the lower edge: its menus come into sight, but its name stays in sight too.
            var last = entriesOf(group).pop().getBoundingClientRect();
            var box = document.getElementById('admin-menu');
            var area = box.getBoundingClientRect();
            var room = button.getBoundingClientRect().top - area.top - document.getElementById('admin-menu-finder').offsetHeight;
            box.scrollTop += Math.max(0, Math.min(last.bottom - area.bottom + 8, room));
        }
    }

    // Spaces and the dots between words do not matter: "약관방침" finds 약관·방침.
    function plain(text) {
        return text.toLowerCase().replace(/[\s·]/g, '');
    }

    function found() {
        return Array.from(nav.querySelectorAll('li.found > a'));
    }

    // Shows only the menus whose name (or whose group's name) has the word, each with its group's name; without a word
    // the folded groups again.
    function find() {
        var word = plain(search.value);
        nav.querySelectorAll('.found-in').forEach(function (note) {
            note.remove();
        });
        found().forEach(function (link) {
            link.classList.remove('bg-slate-100');
            link.parentElement.classList.remove('found', 'col-span-2');
        });
        nav.querySelectorAll('li').forEach(function (entry) {
            entry.classList.toggle('hidden', word !== '');
            if (entry.querySelector('a[href$="/admin/menus"]')) {
                entry.classList.toggle('md:hidden', word === '');
            }
        });
        groups().forEach(function (group) {
            if (!word) {
                setOpen(group, isOpen(group));
            }
        });
        if (word) {
            var group = '';
            nav.querySelectorAll('li').forEach(function (entry) {
                if (entry.classList.contains('nav-group')) {
                    group = nameOf(entry);
                    return;
                }
                var link = entry.querySelector('a');
                if (link && (plain(link.textContent).includes(word) || plain(group).includes(word))) {
                    entry.classList.remove('hidden');
                    entry.classList.add('found', 'col-span-2');
                    var note = document.createElement('span');
                    note.className = 'found-in ml-auto text-xs font-normal text-slate-500';
                    note.textContent = group;
                    link.append(note);
                }
            });
            // The one Enter opens.
            found().slice(0, 1).forEach(function (link) {
                link.classList.add('bg-slate-100');
            });
        }
        document.getElementById('admin-menu-none').textContent = word && !found().length ? '찾는 메뉴가 없습니다.' : '';
    }

    function clear() {
        search.value = '';
        find();
    }

    function findable() {
        nav.addEventListener('click', press);
        search.addEventListener('input', find);
        search.addEventListener('keydown', function (event) {
            if (event.isComposing) {
                return;
            }
            if (event.key === 'Enter' && found().length) {
                // As pressing it, so a screen with something unsaved asks first.
                found()[0].click();
            } else if (event.key === 'Escape' && search.value) {
                // The first Escape empties the field, the next closes the menu on a phone.
                event.preventDefault();
                event.stopPropagation();
                clear();
            }
        });
        // Back to a page the browser kept: its menu as it opened, not as it was searched.
        window.addEventListener('pageshow', function (event) {
            if (event.persisted) {
                clear();
            }
        });
    }

    // The menu's new content after it was rearranged (메뉴 관리); opened groups stay open.
    window.adminMenu = {
        replace: function (nodes) {
            var opened = search ? groups().filter(isOpen).map(nameOf) : [];
            nav.replaceChildren.apply(nav, Array.from(nodes));
            if (search) {
                groups().forEach(function (group) {
                    setOpen(group, isOpen(group) || opened.includes(nameOf(group)));
                });
                find();
            }
        }
    };

    function start() {
        reveal();
        foldable();
        if (search) {
            findable();
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', start);
    } else {
        start();
    }
})();

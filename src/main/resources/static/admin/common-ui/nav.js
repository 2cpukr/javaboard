// The admin menu (admin/layout.html) scrolls inside the sidebar; when the current page's item is out of sight there,
// bring it into view without moving the page itself. On phones the menu is folded behind the header's 메뉴 button.
// A long menu shows only its group names (admin/nav.html :: group): a press opens or closes one, and the field above
// finds menus by name in every group. What is pressed stays where it is: a group opens
// downwards from its name, and the next page of this tab has the same groups open at the same scroll position. So this
// script runs right after the menu, before it is first drawn.
(function () {
    'use strict';

    function reveal() {
        var active = document.querySelector('aside.sidebar a.active');
        if (!active || !active.offsetParent) { // Not shown: folded, or only in the header.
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
            if (!open) {
                place = menu.scrollTop;
            }
            menu.classList.toggle('hidden', !open);
            toggle.setAttribute('aria-expanded', String(open));
            if (open) {
                scrollTo(place);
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
    var box = document.getElementById('admin-menu');
    var noneFound = document.getElementById('admin-menu-none');
    var KEPT = 'admin-menu';
    // Where the menu was scrolled to, while it is folded on a phone or shows what was found.
    var place = 0;

    // Scrolls the menu there, with empty room below when it has become too short for that.
    function scrollTo(top) {
        nav.style.minHeight = '';
        if (box.scrollHeight - box.clientHeight < top) {
            nav.style.minHeight = Math.ceil(nav.offsetHeight + top - (box.scrollHeight - box.clientHeight)) + 'px';
        }
        box.scrollTop = top;
    }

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
        var button = event.target.closest('.nav-group button[aria-expanded]');
        if (!button) {
            return;
        }
        var group = button.closest('.nav-group');
        var top = box.scrollTop;
        setOpen(group, !isOpen(group));
        scrollTo(top);
    }

    // The pin beside a group's name: open on every page of this administrator, whichever computer they use.
    function pin(event) {
        var button = event.target.closest('button[data-pin]');
        if (!button) {
            return;
        }
        var pinned = button.getAttribute('aria-pressed') !== 'true';
        window.adminApi.client(nav.dataset.pins)(button.dataset.pin, { method: 'PUT', json: { pinned: pinned } }).then(function () {
            button.setAttribute('aria-pressed', String(pinned));
            if (pinned) {
                setOpen(button.closest('.nav-group'), true);
            }
        }).catch(window.adminNotice.failed);
    }

    // For the next page of this tab: the open groups (their names) and the scroll position.
    function keep() {
        if (box.clientHeight && !search.value) {
            place = box.scrollTop;
        }
        sessionStorage.setItem(KEPT, JSON.stringify({ open: groups().filter(isOpen).map(nameOf), top: place }));
    }

    function restore() {
        var kept = JSON.parse(sessionStorage.getItem(KEPT) || '{"open":[],"top":0}');
        groups().forEach(function (group) {
            if (kept.open.includes(nameOf(group))) {
                setOpen(group, true);
            }
        });
        place = kept.top;
        scrollTo(place);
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
        var searching = nav.querySelector('.found') !== null || noneFound.textContent !== '';
        if (word && !searching) {
            place = box.scrollTop;
        }
        nav.querySelectorAll('.found-in').forEach(function (note) {
            note.remove();
        });
        found().forEach(function (link) {
            link.classList.remove('bg-slate-100');
            link.parentElement.classList.remove('found', 'col-span-2');
        });
        nav.querySelectorAll('li').forEach(function (entry) {
            entry.classList.toggle('hidden', word !== '');
            if (entry.dataset.inHeader) {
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
        noneFound.textContent = word && !found().length ? '찾는 메뉴가 없습니다.' : '';
        if (word || searching) {
            scrollTo(word ? 0 : place);
        }
    }

    function clear() {
        search.value = '';
        find();
    }

    function findable() {
        nav.addEventListener('click', press);
        nav.addEventListener('click', pin);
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
            var top = box.scrollTop;
            nav.replaceChildren.apply(nav, Array.from(nodes));
            if (search) {
                groups().forEach(function (group) {
                    setOpen(group, isOpen(group) || opened.includes(nameOf(group)));
                });
                find();
                scrollTo(top);
            }
        }
    };

    foldable();
    if (search) {
        restore();
        findable();
        window.addEventListener('pagehide', keep);
    }
    reveal();
})();

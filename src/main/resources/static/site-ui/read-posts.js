"use strict";

// What the reader has read, kept in this browser only (the site keeps nothing of it): each opened post with how many
// comments it had and the last of them. A list then shows what came since, "+3" after a read post's comment count, and
// leaves out its "N"; the post itself puts "N" on just those comments and says how many at its head ("새 댓글 3"), a link
// to the first of them, from where a button leads on to the others ("새 댓글 1/3"). A post opened for the first time keeps
// the site's own marks (the comments of the last hours).
// What stands after a list's title stays in sight on an upright tablet when the title is too long for its lines.
(() => {
    const READ = "javaboard-read-";     // localStorage (partOf): [post, comments, last comment], of every post ever read
    const VISITS = "javaboard-visits";  // sessionStorage: [post, last comment seen before this visit, comments since]
    const MOST_VISITS = 50;
    const WALK = "javaboard-walk";      // sessionStorage: [post, number of the new comment the page being opened comes to]
    const {notifications} = document.currentScript.dataset;
    const page = document.querySelector("#comments[data-post]");

    function entries(storage, key) {
        try {
            const kept = JSON.parse(window[storage].getItem(key));
            return Array.isArray(kept) ? kept.filter(Array.isArray) : [];
        } catch {
            return [];  // No storage in this browser, or not what this script wrote.
        }
    }

    /** The post's entry is put first, and no more than "most" are kept (all of them, when not given); whether it was. */
    function keep(storage, key, entry, most) {
        try {
            const others = entries(storage, key).filter(([post]) => post !== entry[0]);
            window[storage].setItem(key, JSON.stringify([entry, ...others].slice(0, most)));
            return true;
        } catch {
            return false;  // No storage, or no room.
        }
    }

    /**
     * Where a post is kept: with the 256 numbers around it. A page then reads and writes only what its own posts need,
     * however many were read over the years; one record of them all would be read whole by every list.
     */
    const partOf = post => READ + Math.floor(post / 256);

    /** The post's entry of when it was last read, if it was. */
    const readOf = post => entries("localStorage", partOf(post)).find(([kept]) => kept === post);

    /** Nothing is forgotten until the browser has no room left for the site; then the oldest posts, a tenth of the parts. */
    function keepRead(entry) {
        const key = partOf(entry[0]);
        if (keep("localStorage", key, entry)) {
            return;
        }
        try {
            const parts = Object.keys(localStorage).filter(name => name.startsWith(READ))
                .map(name => Number(name.slice(READ.length))).sort((one, other) => one - other);
            parts.slice(0, Math.ceil(parts.length / 10)).forEach(part => localStorage.removeItem(READ + part));
        } catch {
            return;  // No storage: the lists show the post as the site does.
        }
        keep("localStorage", key, entry);
    }

    function mark(look, text, title) {
        const made = document.createElement("span");
        made.className = look;
        made.title = title;
        made.textContent = text;
        return made;
    }

    /** The read posts in the page's lists: "+3" for the comments since instead of the post's "N". May run again. */
    function markLists() {
        for (const link of document.querySelectorAll(":is(.article-row, .recent-list, .board-widget) a[href]")) {
            const post = link.pathname.match(/\/boards\/[^/]+\/(\d+)$/)?.[1];
            const read = post && readOf(Number(post));
            if (!read) {
                continue;
            }
            link.classList.add("read-post");
            link.querySelectorAll(".fresh-mark, .since-mark").forEach(old => old.remove());
            const count = link.querySelector(".comment-mark");
            const since = count ? Number(count.textContent.replace(/\D/g, "")) - read[1] : 0;
            if (since > 0) {
                count.after(mark("since-mark", `+${since}`, `새 댓글 ${since}개`));
            }
        }
    }

    /**
     * The first letters of a title, to the end of a word but for a very long one, "…" (site.css) and the rest, only read out.
     * An emoji is two letters here: half of one at the end is left out.
     */
    function cutTitle(title, text, letters) {
        const seen = text.slice(0, letters + 1).replace(/\s\S{0,15}$/, "").slice(0, letters).replace(/[\ud800-\udbff]$/, "");
        const rest = document.createElement("span");
        rest.className = "sr-only";
        rest.textContent = text.slice(seen.length);
        title.replaceChildren(seen, rest);
        title.classList.add("is-cut");
    }

    /**
     * On an upright tablet a title too long for its lines is cut by the browser (.title-line in site.css), and its marks with
     * it (a phone has them at the end of the row: phone-sheet.css). Those with marks are cut here instead, so much sooner that
     * the marks fit. Halves its way to where: each round writes them all before it reads them all, so that the page is laid
     * out once a round. May run again.
     */
    function fitTitles() {
        for (const title of document.querySelectorAll(".post-title.is-cut")) {
            title.textContent = title.textContent;
            title.classList.remove("is-cut");
        }
        if (!window.matchMedia("(min-width: 768px) and (max-width: 1023px)").matches) {
            return;
        }
        const tooLong = line => line.scrollHeight > line.clientHeight + 1;
        const lines = [...document.querySelectorAll(".title-line")].filter(line => tooLong(line)
            && line.querySelector(".comment-mark, .since-mark, .fresh-mark, .row-badge"));
        const cuts = lines.map(line => {
            const title = line.querySelector(".post-title");
            return {line, title, text: title.textContent, fits: 1, over: title.textContent.length};
        });
        while (cuts.some(cut => cut.over - cut.fits > 1)) {
            const middle = cut => Math.floor((cut.fits + cut.over) / 2);
            cuts.forEach(cut => cutTitle(cut.title, cut.text, middle(cut)));
            cuts.map(cut => tooLong(cut.line)).forEach((over, index) => {
                cuts[index][over ? "over" : "fits"] = middle(cuts[index]);
            });
        }
        cuts.forEach(cut => cutTitle(cut.title, cut.text, cut.fits));
    }

    function showLists() {
        markLists();
        fitTitles();
    }

    /** "N" on the comments after this one, but for the reader's own, and on no other; those comments. */
    function markComments(last) {
        return [...page.querySelectorAll(".comment[id^=comment-]")].filter(comment => {
            comment.querySelector(".fresh-mark")?.remove();
            const since = !comment.dataset.known && Number(comment.id.slice("comment-".length)) > last;
            if (since) {
                comment.querySelector(".comment-author")?.after(mark("fresh-mark", "N", "새 댓글"));
            }
            return since;
        });
    }

    /** Still the same visit to the post: come back to it, its comment pages turned, a comment written, signed in. */
    function goingOn() {
        const arrival = performance.getEntriesByType("navigation")[0]?.type;
        if (document.wasDiscarded || arrival === "back_forward") {
            return true;
        }
        const from = new URL(document.referrer || "about:blank");
        const post = location.pathname;
        return arrival !== "reload" && from.origin === location.origin && (from.pathname === post
            || from.pathname.startsWith(`${post}/`) || from.pathname === post.replace(/\/boards\/.*/, "/login"));
    }

    /**
     * Leads from one new comment to the next, in the order they stand: the link at the post's head to the first, then a
     * button that keeps its place on the screen (fragments/comments), until the last. One on another comment page is found
     * by the server ("?after=…&from=…"), and that page goes on from there. "뒤로" still goes to the page before the post.
     *
     * @param links  the links to the first: a wide screen shows the one at the post's head, a phone the one by the comments' title
     * @param marked the new comments on this page
     * @param last   the last comment seen before them
     * @param since  how many there are, on all pages
     */
    function leadThrough(post, links, marked, last, since) {
        const button = page.querySelector("[data-next-new]");

        /** Where this link goes: to the new comment of this number, on this page or (none given) to the next after that one. */
        const lead = (to, number, comment, after) => {
            to.href = comment ? `#${comment.id}`
                : `${location.pathname}?after=${last}${after ? `&from=${after.id.slice("comment-".length)}` : ""}`;
            to.onclick = event => {
                if (event.ctrlKey || event.metaKey || event.shiftKey) {
                    return;
                }
                if (comment) {
                    event.preventDefault();
                    window.javaboardComeToComment(comment);
                    goOn(number, comment);
                } else {
                    keep("sessionStorage", WALK, [post, number], 1);
                }
            };
        };
        /** The reader is at this one now. */
        const goOn = (number, comment) => {
            const left = marked.slice(marked.indexOf(comment) + 1);
            const all = Math.max(since, number + left.length);
            if (button) {
                lead(button, number + 1, left[0], comment);
                button.querySelector("span").textContent = `새 댓글 ${number}/${all}`;
                button.parentElement.hidden = number === all;
            }
        };

        // Of several comment pages, only the first has the first of them all.
        const first = page.querySelector(".comment-pages a[rel=prev]") ? undefined : marked[0];
        links.forEach(link => lead(link, 1, first));
        const walk = entries("sessionStorage", WALK).find(([walked]) => walked === post);
        if (walk) {
            sessionStorage.removeItem(WALK);
            const here = `comment-${new URLSearchParams(location.search).get("c")}`;
            const comment = marked.find(each => each.id === here);
            if (comment) {
                goOn(walk[1], comment);
            }
        }
    }

    /** The post is read now; what came since the reader's last visit is marked, for as long as this visit lasts. */
    function openPost() {
        const post = Number(page.dataset.post);
        const comments = Number(page.dataset.count);
        const read = readOf(post);
        const visit = goingOn() ? entries("sessionStorage", VISITS).find(([opened]) => opened === post) : undefined;
        const last = visit ? visit[1] : read?.[2] ?? null;
        let since = visit ? visit[2] : read ? comments - read[1] : 0;
        if (last !== null) {
            const marked = markComments(last);
            // One page shows them all; of several, the others' are only known by the count.
            since = page.querySelector(".comment-pages") ? Math.max(since, marked.length) : marked.length;
            const notes = [...document.querySelectorAll("[data-new-comments]")];
            if (notes.length && since > 0) {
                const links = notes.map(note => note.querySelector("a"));
                links.forEach(link => link.textContent = `새 댓글 ${since}`);
                leadThrough(post, links, marked, last, since);
                notes.forEach(note => note.hidden = false);
            }
        }
        // Comments kept for members (no data-last) are counted only.
        keepRead([post, comments, page.dataset.last ? Number(page.dataset.last) : read?.[2] ?? null]);
        keep("sessionStorage", VISITS, [post, last, since], MOST_VISITS);
    }

    window.javaboardWhenShown(() => {
        if (page) {
            openPost();
        }
        showLists();
        // A member's notifications about what this post's page shows (ShownNotifications): read now.
        const token = document.querySelector("input[name=_csrf]")?.value;
        if (notifications && token) {
            navigator.sendBeacon(notifications, new URLSearchParams({_csrf: token}));
        }
    });

    // A list gone back to as it was, or left open while posts are read in other tabs.
    window.addEventListener("pageshow", event => event.persisted && showLists());
    window.addEventListener("storage", event => event.newValue && event.key.startsWith(READ) && showLists());
    // Notices shown again (site-ui/hidden-notices.js): their titles have not been fitted yet.
    document.addEventListener("javaboard:rows", fitTitles);
    // The phone turned to its side; a phone's address bar coming and going changes the height only.
    let width = window.innerWidth;
    window.addEventListener("resize", () => {
        if (window.innerWidth !== width) {
            width = window.innerWidth;
            fitTitles();
        }
    });
})();

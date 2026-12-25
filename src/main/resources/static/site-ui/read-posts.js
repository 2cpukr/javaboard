"use strict";

// What the reader has read, kept in this browser only (the site keeps nothing of it): each opened post with how many
// comments it had and the last of them. A list then shows what came since, "+3" after a read post's comment count, and
// leaves out its "N"; the post itself puts "N" on just those comments and says how many at its head ("새 댓글 3"), a link
// to the first of them. A post opened for the first time keeps the site's own marks (the comments of the last hours).
(() => {
    const READ = "javaboard-read";      // localStorage: [post, comments, last comment], the latest read first
    const VISITS = "javaboard-visits";  // sessionStorage: [post, last comment seen before this visit, comments since]
    const MOST = {[READ]: 1000, [VISITS]: 50};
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

    function keep(storage, key, entry) {
        try {
            const others = entries(storage, key).filter(([post]) => post !== entry[0]);
            window[storage].setItem(key, JSON.stringify([entry, ...others].slice(0, MOST[key])));
        } catch {
            // No storage, or no room: the lists show the post as the site does.
        }
    }

    /** The look of the site's "N" (fragments/board.html, newMark). */
    function mark(text, title) {
        const made = document.createElement("span");
        made.className = "fresh-mark shrink-0 rounded bg-rose-500 px-1 text-[0.6rem] font-bold leading-4 text-white";
        made.title = title;
        made.textContent = text;
        return made;
    }

    /** The read posts in the page's lists: "+3" for the comments since instead of the post's "N". May run again. */
    function markLists() {
        const read = new Map(entries("localStorage", READ).map(([post, comments]) => [post, comments]));
        for (const link of document.querySelectorAll(":is(.article-row, .recent-list, .board-widget) a[href]")) {
            const before = read.get(Number(link.pathname.match(/\/boards\/[^/]+\/(\d+)$/)?.[1]));
            if (before === undefined) {
                continue;
            }
            link.classList.add("read-post");
            link.querySelectorAll(".fresh-mark").forEach(old => old.remove());
            const count = link.querySelector(".comment-mark");
            const since = count ? Number(count.textContent.replace(/\D/g, "")) - before : 0;
            if (since > 0) {
                count.after(mark(`+${since}`, `새 댓글 ${since}개`));
            }
        }
    }

    /** "N" on the comments after this one, but for the reader's own, and on no other; those comments. */
    function markComments(last) {
        return [...page.querySelectorAll(".comment[id^=comment-]")].filter(comment => {
            comment.querySelector(".fresh-mark")?.remove();
            const since = !comment.dataset.known && Number(comment.id.slice("comment-".length)) > last;
            if (since) {
                comment.querySelector(".comment-time")?.after(mark("N", "새 댓글"));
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

    /** The post is read now; what came since the reader's last visit is marked, for as long as this visit lasts. */
    function openPost() {
        const post = Number(page.dataset.post);
        const comments = Number(page.dataset.count);
        const of = ([opened]) => opened === post;
        const read = entries("localStorage", READ).find(of);
        const visit = goingOn() ? entries("sessionStorage", VISITS).find(of) : undefined;
        const last = visit ? visit[1] : read?.[2] ?? null;
        let since = visit ? visit[2] : read ? comments - read[1] : 0;
        if (last !== null) {
            const marked = markComments(last);
            // One page shows them all; of several, the others' are only known by the count.
            since = page.querySelector(".comment-pages") ? Math.max(since, marked.length) : marked.length;
            const note = document.querySelector("[data-new-comments]");
            if (note && since > 0) {
                const link = note.querySelector("a");
                link.textContent = `새 댓글 ${since}`;
                link.href = marked.length > 0 ? `#${marked[0].id}` : `${location.pathname}?after=${last}`;
                note.hidden = false;
            }
        }
        // Comments kept for members (no data-last) are counted only.
        keep("localStorage", READ, [post, comments, page.dataset.last ? Number(page.dataset.last) : read?.[2] ?? null]);
        keep("sessionStorage", VISITS, [post, last, since]);
    }

    window.javaboardWhenShown(() => {
        if (page) {
            openPost();
        }
        markLists();
        // A member's notifications about what this post's page shows (ShownNotifications): read now.
        const token = document.querySelector("input[name=_csrf]")?.value;
        if (notifications && token) {
            navigator.sendBeacon(notifications, new URLSearchParams({_csrf: token}));
        }
    });

    // A list gone back to as it was, or left open while posts are read in other tabs.
    window.addEventListener("pageshow", event => event.persisted && markLists());
    window.addEventListener("storage", event => event.key === READ && markLists());
})();

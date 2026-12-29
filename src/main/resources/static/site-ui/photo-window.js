"use strict";

// A press on a picture that the page shows smaller than it is, in a comment or a post, shows the larger one in a window
// over the page instead of a new tab; one shown at its full size cannot be pressed. The window's picture fits the screen; one shrunk for that has "원본 크기", which a press on the photo does too, and then scrolls.
// A daily vote's photo and its candidates' small ones (templates/games/vote.html) too. "원본 보기" of an attached picture opens there too. ×, Escape and a press outside close it. The link still opens a new tab with Ctrl, the middle button or without scripts.
(() => {
    let dialog = null;
    let photo, size, problem;

    const element = (tag, className, text = "") =>
        Object.assign(document.createElement(tag), {className, textContent: text});

    function make() {
        dialog = element("dialog", "photo-window");
        dialog.setAttribute("aria-labelledby", "photo-window-title");
        const title = element("h2", "box-title");
        title.id = "photo-window-title";
        size = element("button", "photo-window-size");
        size.type = "button";
        const close = element("button", "form-window-close", "×");
        close.type = "button";
        close.setAttribute("aria-label", "닫기");
        const head = element("header", "photo-window-head");
        head.append(title, size, close);
        const frame = element("div", "photo-window-photo");
        photo = element("img", "");
        frame.append(photo);
        dialog.append(head, frame);
        document.body.append(dialog);

        close.addEventListener("click", () => dialog.close());
        size.addEventListener("click", () => full(!dialog.classList.contains("is-full")));
        photo.addEventListener("click", () => {
            if (!size.hidden) {
                full(!dialog.classList.contains("is-full"));
            }
        });
        dialog.addEventListener("click", event => {
            if (event.target === dialog) {
                dialog.close();
            }
        });
        photo.addEventListener("load", measure);
        problem = element("p", "photo-window-problem", "사진을 열지 못했습니다.");
        problem.setAttribute("role", "alert");
        frame.append(problem);
        photo.addEventListener("error", () => failed(true));
        window.addEventListener("resize", measure);
    }

    function full(on) {
        dialog.classList.toggle("is-full", on);
        size.textContent = on ? "화면에 맞추기" : "원본 크기";
    }

    function failed(on) {
        photo.hidden = on;
        problem.hidden = !on;
    }

    /** Offers the full size only for a photo that the screen shrank. */
    function measure() {
        if (dialog.open && !dialog.classList.contains("is-full")) {
            const shrunk = photo.naturalWidth > photo.clientWidth + 1;
            size.hidden = !shrunk;
            dialog.classList.toggle("is-shrunk", shrunk);
        }
    }

    // The width of a small copy (AttachmentStore.SMALL_WIDTH): one as wide has a larger picture behind it.
    const SMALL = 400;
    // Links to the larger one around a small copy.
    const COPIES = ".comment-photo, .vote-thumb";
    const PICTURES = ".comment-photo img, .vote-thumb img, .vote-photo img, .article-content img, .attachment-image img";

    /** The address of the larger picture, null for one that is already as large as it gets. */
    function larger(img) {
        const link = img.closest("a");
        if (link?.matches(".comment-photo")) {
            // The page says how wide the one behind it is (CommentPhoto).
            return img.dataset.width > img.clientWidth + 1 ? link.dataset.href : null;
        }
        if (link?.matches(COPIES)) {
            return img.naturalWidth >= SMALL || img.naturalWidth > img.clientWidth + 1 ? link.dataset.href : null;
        }
        if (link) {
            return link.matches(".rich-original") ? link.href : null;
        }
        return img.getAttribute("width") > img.clientWidth + 1 ? img.src : null;
    }

    /** Lets a shrunk picture be pressed, and no other. */
    function mark(img) {
        const link = img.closest("a");
        if (link?.matches(".rich-original") || !img.clientWidth) {
            return;
        }
        if (link?.matches(COPIES)) {
            link.dataset.href ??= link.href;
        }
        const href = larger(img);
        if (link?.matches(COPIES)) {
            href ? link.setAttribute("href", href) : link.removeAttribute("href");
        } else if (!link) {
            img.classList.toggle("photo-shrunk", !!href);
            href ? img.setAttribute("role", "button") : img.removeAttribute("role");
            href ? img.tabIndex = 0 : img.removeAttribute("tabindex");
        }
    }

    const markAll = () => document.querySelectorAll(PICTURES).forEach(img => img.complete && mark(img));
    document.addEventListener("load", event => event.target.matches?.(PICTURES) && mark(event.target), true);
    window.addEventListener("resize", markAll);
    markAll();

    /** @param img the picture on the page, null for a link in words ("원본 보기" of an attached one) */
    function open(img, href) {
        if (!dialog) {
            make();
        }
        dialog.querySelector("h2").textContent = img?.closest(".comment-photo") ? "댓글 사진" : "사진";
        full(false);
        size.hidden = true;
        failed(false);
        photo.alt = img?.alt ?? "";
        photo.src = href;
        dialog.showModal();
        measure();
    }

    document.addEventListener("click", event => {
        if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) {
            return;
        }
        const link = event.target.closest("a");
        const words = link?.matches(".original-link");
        const img = words ? null : link?.querySelector("img") ?? event.target;
        const href = words ? link.href : img.matches(PICTURES) ? larger(img) : null;
        if (href) {
            event.preventDefault();
            open(img, href);
        }
    });
    document.addEventListener("keydown", event => {
        if ((event.key === "Enter" || event.key === " ") && event.target.matches(".photo-shrunk")) {
            event.preventDefault();
            open(event.target, larger(event.target));
        }
    });
})();

"use strict";

// Share buttons of a post page (fragments/share :: buttons, one per ShareTarget). Each button's data-share names its
// handler; a target with its own script adds one with window.javaboardShare.register(key, handler), where handler gets
// { url, title, text, button, done(message) }; done shows the message as a toast (site-ui/toast.js). URL copy ("url") is built in (site-ui/copy-text.js copies).
(() => {
    const handlers = new Map();
    window.javaboardShare = {
        register(key, handler) {
            handlers.set(key, handler);
        }
    };

    handlers.set("url", async share => {
        try {
            await window.javaboardCopy(share.url);
            share.done("주소를 복사했습니다.");
        } catch (error) {
            share.done("복사하지 못했습니다. 주소창의 주소를 복사해 주세요.");
        }
    });

    function start() {
        for (const box of document.querySelectorAll(".post-share")) {
            for (const button of box.querySelectorAll("button[data-share]")) {
                button.addEventListener("click", () => {
                    const handler = handlers.get(button.dataset.share);
                    if (!handler) {
                        return;
                    }
                    handler({
                        url: box.dataset.shareUrl,
                        title: box.dataset.shareTitle,
                        text: box.dataset.shareText,
                        button,
                        done(message) {
                            window.javaboardToast(message, button);
                        }
                    });
                });
            }
        }
    }

    // Targets' own scripts load after this one (defer keeps order) and register before the page is ready.
    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", start);
    } else {
        start();
    }
})();

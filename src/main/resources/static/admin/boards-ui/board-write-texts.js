"use strict";

// A board's write template and post notice (the 양식 button on admin/boards.html): read into #write-texts-dialog,
// saved together. Each is written as plain text or in the web editor (site-ui/text-or-editor.js).
(() => {
    const request = window.adminApi.client("../api/admin/boards");
    const form = document.querySelector("#write-texts-form");
    let takesText = false; // The board's posts are plain text.

    /** One of the two: what the form holds of it. */
    function part(name) {
        const box = form.querySelector(`[data-written="${name}"]`);
        const text = window.javaboardTextOrEditor(box, form.elements[`${name}Format`]);
        // The editor tells of its changes on its hidden text box, which does not bubble.
        text.rich.addEventListener("input", () => {
            box.querySelector("input[name=contentDoc]").value = text.rich.javaboardDoc();
            window.adminDialogs.tell(form.closest("dialog"));
        });
        return {
            fill: text.fill,
            values: () => text.inEditor() ? { [`${name}Doc`]: text.rich.javaboardDoc() } : { [name]: text.plain.value }
        };
    }

    const template = part("template");
    const notice = part("notice");

    form.querySelector("input[name=templateFormat][value=RICH]").addEventListener("change", event => {
        if (takesText) {
            window.askBox(event.target.closest("label"), "이 게시판의 본문은 텍스트만 받습니다.", {
                note: "굵은 글씨나 표 같은 꾸밈은 빠지고 글자만 글쓰기 칸에 들어갑니다.",
                answers: [{ label: "확인", answer: true }]
            });
        }
    });

    for (const button of document.querySelectorAll(".edit-write-texts")) {
        button.addEventListener("click", () => {
            takesText = button.dataset.contentEditor !== "RICH";
        });
    }

    window.adminDialogs.loaded({
        buttons: ".edit-write-texts",
        dialog: document.querySelector("#write-texts-dialog"),
        errors: document.querySelector("#write-texts-errors"),
        submit: document.querySelector("#write-texts-submit"),
        labels: { template: "글쓰기 양식", templateDoc: "글쓰기 양식", notice: "안내문", noticeDoc: "안내문", noticePosition: "안내문 위치" },
        load: id => request(`${id}/write-texts`),
        fill(fields, texts, name) {
            fields.templateEnabled.checked = texts.templateEnabled;
            template.fill(texts.template, texts.templateDoc);
            fields.noticePosition.value = texts.noticePosition;
            notice.fill(texts.notice, texts.noticeDoc);
            document.querySelector("#write-texts-title").textContent = `${name} 양식·안내문`;
        },
        save: (id, fields) => request(`${id}/write-texts`, {
            method: "PUT",
            json: {
                ...template.values(),
                templateEnabled: fields.templateEnabled.checked,
                ...notice.values(),
                noticePosition: fields.noticePosition.value,
            },
        }),
        doneMessage: name => `'${name}' 양식·안내문을 저장했습니다.`,
    });
})();

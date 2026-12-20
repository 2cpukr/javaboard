"use strict";

// A board's points (the 포인트 button on admin/boards.html): read, edited in #points-dialog and saved.
(() => {
    const request = window.adminApi.client("../api/admin/boards");
    const numbers = ["write", "read", "comment", "articleDelete", "commentDelete", "recommended"];
    window.adminDialogs.loaded({
        buttons: ".edit-points",
        dialog: document.querySelector("#points-dialog"),
        errors: document.querySelector("#points-errors"),
        submit: document.querySelector("#points-submit"),
        labels: { enabled: "포인트 사용", write: "글쓰기", read: "글 읽기", comment: "댓글 쓰기",
            articleDelete: "글 삭제", commentDelete: "댓글 삭제", recommended: "추천 받기" },
        load: id => request(`${id}/points`),
        fill(fields, rules, name) {
            fields.enabled.checked = rules.enabled;
            for (const number of numbers) {
                fields[number].value = rules[number];
            }
            document.querySelector("#points-title").textContent = `${name} 포인트`;
        },
        save(id, fields) {
            const json = { enabled: fields.enabled.checked };
            for (const number of numbers) {
                json[number] = Number(fields[number].value);
            }
            return request(`${id}/points`, { method: "PUT", json });
        },
        doneMessage: name => `'${name}' 포인트를 저장했습니다.`,
    });
})();

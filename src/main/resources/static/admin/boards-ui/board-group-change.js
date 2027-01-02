"use strict";

// The board form's 게시판 그룹 (admin/boards.html): a board without permissions of its own takes those of the group it is
// moved to, with who looks after it. Picking another group says so in a box under it (field-note.js), with what changes, before it is saved.
// boardGroupChange(form) gives reset(data), called with the board's data-* (null for a new one) as the form is filled.
window.boardGroupChange = form => {
    const select = form.elements.groupId;
    const { say } = window.adminFieldNote(select);
    const request = window.adminApi.client("../api/admin/acl/BOARD_GROUP");
    let board = null;
    // Counts the choices, so an answer for the one before is dropped.
    let asked = 0;

    const nameOf = id => [...select.options].find(option => option.value === id)?.text ?? "";

    function changes(was, now) {
        return now.permissions.map(permission => [permission, window.adminAcl.who(was.rows, permission),
            window.adminAcl.who(now.rows, permission)]).filter(([, before, after]) => before !== after)
            .map(([permission, before, after]) => `${window.adminAcl.names[permission] ?? permission}: ${before} → ${after}`);
    }

    async function tell() {
        const mine = ++asked;
        if (!board || select.value === board.groupId) {
            say([]);
            return;
        }
        if (board.ownRules === "true") {
            say(["권한을 따로 정한 게시판이라 권한과 맡은 사람은 그대로입니다."], { show: true });
            return;
        }
        const follows = `저장하면 권한과 맡은 사람이 '${nameOf(select.value)}' 그룹과 같아집니다.`;
        say([follows], { show: true });
        try {
            const [was, now] = await Promise.all([board.groupId, select.value].map(id => request(encodeURIComponent(id))));
            if (mine === asked) {
                const changed = changes(was, now);
                say(changed.length ? [follows, ...changed] : [`저장하면 '${nameOf(select.value)}' 그룹의 권한을 따릅니다. 지금과 달라지는 권한은 없습니다.`]);
            }
        } catch {
            // An administrator without the 게시판 그룹 menu, or no answer: what was said stands.
        }
    }

    select.addEventListener("change", tell);
    return {
        reset(data) {
            board = data ? { groupId: data.groupId, ownRules: data.ownRules } : null;
            tell();
        }
    };
};

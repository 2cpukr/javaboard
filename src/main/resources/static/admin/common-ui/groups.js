"use strict";

// An admin screen arranged in groups (admin/groups.html fragments): adds, renames, moves and deletes groups, and moves
// items (.move-item in an element with data-key) one place. The screen's script calls
// adminGroups.attach(request, ungrouped) with its API client (adminApi.client) and the name of "no group"; 메뉴 관리, which
// does not reload, uses the parts (nameDialog, remove, place).
window.adminGroups = (function () {
    const fieldLabels = { name: "그룹 이름" };

    function alertError(error) {
        window.alert(error.status ? error.message : window.adminApi.connectionError);
    }

    function groupOf(element) {
        const section = element.closest(".setting-group");
        return { id: section.dataset.groupId, name: section.dataset.groupName };
    }

    // Sends the request and reloads the page, or shows what went wrong.
    function sendThenReload(send) {
        return async () => {
            try {
                await send();
                window.adminNotice.reloadWith();
            } catch (error) {
                alertError(error);
            }
        };
    }

    // The group name dialog: returns open(group), null = a new group. saved(message, dialog) runs after saving (reloads the page).
    function nameDialog(request, saved = (message, dialog) => window.adminDialogs.finish(dialog, message)) {
        const dialog = document.querySelector("#group-dialog");
        const form = document.querySelector("#group-form");
        const errors = document.querySelector("#group-errors");
        const submit = document.querySelector("#group-submit");
        let renaming = null;

        form.addEventListener("submit", async event => {
            event.preventDefault();
            const name = form.elements.name.value.trim();
            submit.disabled = true;
            try {
                if (renaming) {
                    await request(`groups/${renaming.id}`, { method: "PATCH", json: { name } });
                    saved(`그룹 '${name}'(으)로 이름을 바꿨습니다.`, dialog);
                } else {
                    await request("groups", { method: "POST", json: { name } });
                    saved(`그룹 '${name}'을(를) 추가했습니다.`, dialog);
                }
            } catch (error) {
                window.adminApi.showErrors(errors, error, fieldLabels);
            } finally {
                submit.disabled = false;
            }
        });

        return function open(group) {
            renaming = group;
            form.reset();
            errors.hidden = true;
            document.querySelector("#group-title").textContent = group ? "그룹 이름 변경" : "그룹 추가";
            form.elements.name.value = group?.name ?? "";
            window.adminDialogs.open(dialog);
        };
    }

    // Asks by the button, then deletes the group; resolves to what to tell, or to nothing when it was not deleted.
    async function remove(request, button, group, ungrouped) {
        if (!await window.askBox(button, `그룹 '${group.name}'을(를) 삭제할까요? 그룹의 항목은 ${ungrouped}(으)로 옮겨집니다.`)) {
            return null;
        }
        try {
            await request(`groups/${group.id}`, { method: "DELETE" });
            return `그룹 '${group.name}'을(를) 삭제했습니다.`;
        } catch (error) {
            alertError(error);
            return null;
        }
    }

    function attach(request, ungrouped) {
        const open = nameDialog(request);

        document.querySelector("#new-group").addEventListener("click", () => open(null));

        for (const button of document.querySelectorAll(".rename-group")) {
            button.addEventListener("click", () => open(groupOf(button)));
        }

        for (const button of document.querySelectorAll(".move-group")) {
            button.addEventListener("click", sendThenReload(() => request(`groups/${groupOf(button).id}`,
                { method: "PATCH", json: { direction: button.dataset.direction } })));
        }

        for (const button of document.querySelectorAll(".delete-group")) {
            button.addEventListener("click", async () => {
                const message = await remove(request, button, groupOf(button), ungrouped);
                if (message) {
                    window.adminNotice.reloadWith(message);
                }
            });
        }

        for (const button of document.querySelectorAll(".move-item")) {
            const key = button.closest("[data-key]").dataset.key;
            button.addEventListener("click", sendThenReload(() => place(request, key, { direction: button.dataset.direction })));
        }
    }

    // Moves an item: { direction } one place, or { groupId, before } into a group (null = no group) in front of another
    // item (its key; without it last).
    function place(request, key, body) {
        return request(`${encodeURIComponent(key)}/place`, { method: "PATCH", json: body });
    }

    return { attach, nameDialog, remove, place, sendThenReload, alertError };
})();

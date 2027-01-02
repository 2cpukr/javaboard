"use strict";

// The member levels page (templates/admin/member-levels.html): the highest level, and each level's name and icon.
const request = window.adminApi.client("../api/admin/member-levels");
const labels = { highest: "최고 레벨", name: "이름", iconFile: "아이콘", file: "아이콘" };
const highestForm = document.querySelector("#highest-form");
const highestErrors = document.querySelector("#highest-errors");
const highestSubmit = document.querySelector("#highest-submit");
const lowerDialog = document.querySelector("#lower-dialog");
const lowerForm = document.querySelector("#lower-form");
const lowerErrors = document.querySelector("#lower-errors");
const lowerSubmit = document.querySelector("#lower-submit");
/** Level number → name, as the table shows them. */
const levelNames = new Map([...document.querySelectorAll(".level-row")]
    .map(row => [Number(row.dataset.level), row.querySelector(".level-name").textContent]));
let lowerTo = null;
const levelForm = document.querySelector("#level-form");
const levelErrors = document.querySelector("#level-errors");
const preview = document.querySelector("#icon-preview");
const remove = document.querySelector("#icon-remove");

const saveHighest = async (highest, moves) => {
    await request("highest", { method: "PUT", json: { highest, moves } });
    window.adminDialogs.finish(lowerDialog, `최고 레벨을 ${highest}(으)로 저장했습니다.`);
};

highestForm.addEventListener("submit", async event => {
    event.preventDefault();
    const highest = Number(highestForm.elements.highest.value);
    highestSubmit.disabled = true;
    try {
        await window.adminApi.requireDrawn(highestForm);
        // Lowering: whatever uses a level that goes away asks for its new level first.
        const uses = highest < levelNames.size && highest >= 2 ? await request(`highest/${encodeURIComponent(highest)}/uses`, {}) : [];
        if (uses.length) {
            askMoves(highest, uses);
        } else {
            await saveHighest(highest);
        }
    } catch (error) {
        window.adminApi.showErrors(highestErrors, error, labels, highestForm);
    } finally {
        highestSubmit.disabled = false;
    }
});

/** One line of the lowering dialog: a use and the level it moves to (the new highest one until another is picked). */
function moveRow(use, highest) {
    const row = document.querySelector("#lower-row").content.cloneNode(true);
    const select = row.querySelector("select");
    row.querySelector(".lower-label").textContent = use.label;
    row.querySelector(".lower-detail").textContent = use.detail ?? "";
    row.querySelector(".lower-from").textContent = use.members ? "→" : `레벨 ${use.level} 이상 →`;
    select.name = use.key;
    select.setAttribute("aria-label", `${use.label}: 옮길 레벨`);
    for (let level = 2; level <= highest; level++) {
        select.add(new Option(use.members ? `${level}. ${levelNames.get(level)}` : `레벨 ${level} 이상`, level));
    }
    select.value = highest;
    return row;
}

function askMoves(highest, uses) {
    const current = levelNames.size;
    const members = uses.filter(use => use.members);
    const others = uses.filter(use => !use.members);
    const count = members.reduce((sum, use) => sum + use.members, 0);
    lowerTo = highest;
    document.querySelector("#lower-title").textContent = `최고 레벨을 ${current}에서 ${highest}(으)로 낮추기`;
    document.querySelector("#lower-gone").textContent = highest + 1 === current
        ? `없어지는 레벨: ${current}` : `없어지는 레벨: ${highest + 1}~${current}`;
    for (const [id, list] of [["#lower-members", members], ["#lower-others", others]]) {
        document.querySelector(id).hidden = !list.length;
        document.querySelector(`${id} ul`).replaceChildren(...list.map(use => moveRow(use, highest)));
    }
    lowerSubmit.textContent = count ? `회원 ${count.toLocaleString("ko-KR")}명 옮기고 낮추기` : "낮추기";
    lowerErrors.hidden = true;
    window.adminDialogs.open(lowerDialog);
}

lowerForm.addEventListener("submit", async event => {
    event.preventDefault();
    lowerSubmit.disabled = true;
    try {
        await window.adminApi.requireDrawn(highestForm, { dialog: lowerDialog });
        await saveHighest(lowerTo, Object.fromEntries([...lowerForm.querySelectorAll("select")]
            .map(select => [select.name, Number(select.value)])));
    } catch (error) {
        window.adminApi.showErrors(lowerErrors, error, labels);
    } finally {
        lowerSubmit.disabled = false;
    }
});

function showIcon(url) {
    preview.hidden = !url;
    remove.hidden = !url;
    if (url) {
        preview.src = url;
    } else {
        preview.removeAttribute("src");
    }
}

// Uploads a chosen icon at once; the level is saved with the name the server gives it.
levelForm.elements.iconUpload.addEventListener("change", async () => {
    const file = levelForm.elements.iconUpload.files[0];
    if (!file) {
        return;
    }
    const body = new FormData();
    body.append("file", file);
    try {
        const uploaded = await request("icons", { method: "POST", body });
        levelForm.elements.iconFile.value = uploaded.iconFile;
        showIcon(uploaded.url);
        levelErrors.hidden = true;
    } catch (error) {
        levelForm.elements.iconUpload.value = "";
        window.adminApi.showErrors(levelErrors, error, labels);
    }
});

remove.addEventListener("click", () => {
    levelForm.elements.iconFile.value = "";
    levelForm.elements.iconUpload.value = "";
    showIcon(null);
});

window.adminDialogs.editor({
    dialog: document.querySelector("#level-dialog"),
    title: document.querySelector("#level-title"),
    titles: { edit: "레벨 수정" },
    editButtons: ".edit-level",
    errors: levelErrors,
    submit: document.querySelector("#level-submit"),
    labels,
    fill(fields, data) {
        fields.name.value = data.name;
        fields.iconFile.value = data.iconFile ?? "";
        showIcon(data.iconUrl);
    },
    save(id, fields) {
        return request(encodeURIComponent(id), {
            method: "PUT",
            json: { name: fields.name.value, iconFile: fields.iconFile.value || null }
        });
    },
    doneMessage: (fields, adding, saved) => `레벨 ${saved.level} '${saved.name}'을(를) 저장했습니다.`
});

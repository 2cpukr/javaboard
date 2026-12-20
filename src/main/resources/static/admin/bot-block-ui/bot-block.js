"use strict";

// The bot block page: the rules, the empty User-Agent switch and robots.txt are saved together through
// PUT ../api/admin/bot-block; the boxes then show the values as stored (trimmed, repeats merged).
const request = window.adminApi.client("../api/admin/bot-block");
const form = document.querySelector("#bot-block-form");
const errors = document.querySelector("#bot-block-errors");
const rules = form.elements.userAgents;
const robots = form.elements.robotsTxt;
const blockEmpty = form.elements.blockEmpty;
const ruleCount = document.querySelector("#rule-count");

function countRules(text) {
    return new Set(text.split(/\r?\n/).map(rule => rule.trim().toLowerCase()).filter(Boolean)).size;
}

rules.addEventListener("input", () => {
    ruleCount.textContent = countRules(rules.value);
});

// "추천 목록 넣기" adds the recommended rules the box does not have yet, at the end; saving is still up to the admin.
document.querySelector("#add-recommended")?.addEventListener("click", event => {
    const have = new Set(rules.value.split(/\r?\n/).map(rule => rule.trim().toLowerCase()).filter(Boolean));
    const missing = event.currentTarget.dataset.rules.split(",").filter(rule => !have.has(rule));
    if (missing.length) {
        rules.value = [rules.value.trimEnd(), ...missing].filter(Boolean).join("\n");
        ruleCount.textContent = countRules(rules.value);
    }
    rules.focus();
});

window.adminApi.saveForm(form, {
    errors,
    labels: { userAgents: rules.dataset.label, robotsTxt: robots.dataset.label },
    send: () => request("", {
        method: "PUT",
        json: { userAgents: rules.value, blockEmpty: blockEmpty.checked, robotsTxt: robots.value }
    }),
    done: saved => {
        rules.value = saved.userAgents;
        robots.value = saved.robotsTxt;
        blockEmpty.checked = saved.blockEmpty;
        ruleCount.textContent = saved.ruleCount;
        return "봇 차단 설정을 저장했습니다.";
    }
});

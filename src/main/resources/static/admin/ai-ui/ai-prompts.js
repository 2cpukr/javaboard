"use strict";

// The prompt boxes of admin/ai-prompts.html, for each screen that asks the AIs something: one AI's are
// shown at a time and saved with the screen's bar (PUT prompts/{ai}, common-ui/setting-forms.js), and a try asks every
// model there is a key for with the prompts as they stand in their boxes, saved or not (POST try); each model's answer, or why there is none, comes
// under what was tried.
window.aiPrompts = {
    /**
     * @param request the screen's API client
     * @param trying  the form of what is tried
     * @param labels  the names of its fields, for errors
     * @param tried   what is sent of it
     */
    attach({ request, trying, labels, tried }) {
        // "prompt", and "detail" on the screen that asks for both.
        const boxesOf = form => [...form.querySelectorAll("textarea[data-first]")];
        const typed = name => Object.fromEntries(prompts.filter(form => form.elements[name]).map(form => [form.dataset.ai, form.elements[name].value]));
        const prompts = [...document.querySelectorAll(".prompt-form")];

        const choices = [...document.querySelectorAll("[name=prompt-ai]")];
        function choose(ai) {
            choices.forEach(choice => { choice.checked = choice.value === ai; });
            prompts.forEach(form => { form.hidden = form.dataset.ai !== ai; });
        }
        choices.forEach(choice => choice.addEventListener("change", () => choose(choice.value)));
        choose((choices.find(choice => choice.checked) ?? choices[0]).value);

        for (const form of prompts) {
            const boxes = boxesOf(form);
            window.adminSettingForms.add(form, {
                send: () => request(`prompts/${form.dataset.ai}`, { method: "PUT", json: Object.fromEntries(boxes.map(box => [box.name, box.value])) }),
                done: `${form.dataset.name} 프롬프트를 저장했습니다.`
            });
            form.addEventListener("setting-wanted", () => choose(form.dataset.ai));
            form.querySelector("[data-first-prompt]").addEventListener("click", () => {
                boxes.forEach(box => { box.value = box.dataset.first; });
                form.dispatchEvent(new Event("input", { bubbles: true })); // As if typed: it is not saved yet.
                boxes[0].focus();
            });
        }

        const answers = trying.querySelector(".try-results");
        const shape = trying.querySelector(".try-shape");

        function answer(result) {
            const place = shape.content.firstElementChild.cloneNode(true);
            const write = (name, text) => {
                const line = place.querySelector(`.try-${name}`);
                line.textContent = text ?? "";
                line.hidden = !text;
            };
            write("name", result.by.name);
            write("source", result.source);
            write("took", result.by.took);
            write("title", result.title);
            write("summary", result.summary);
            const lines = place.querySelector(".try-lines");
            lines.replaceChildren(...(result.lines ?? []).map(line => Object.assign(document.createElement("li"), { textContent: line })));
            lines.hidden = !result.lines?.length;
            write("failure", result.failure);
            return place;
        }

        const button = trying.querySelector("button[type=submit]");
        const errors = trying.querySelector("[role=alert]");
        trying.addEventListener("submit", async event => {
            event.preventDefault();
            const label = button.textContent;
            button.disabled = true;
            button.textContent = "묻는 중...";
            errors.replaceChildren();
            errors.hidden = true;
            answers.hidden = true;
            try {
                const results = await request("try", {
                    method: "POST",
                    json: { ...tried(trying.elements), prompts: typed("prompt"), details: typed("detail") }
                });
                answers.replaceChildren(...results.map(answer));
                answers.hidden = false;
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
            } finally {
                button.disabled = false;
                button.textContent = label;
            }
        });
    }
};

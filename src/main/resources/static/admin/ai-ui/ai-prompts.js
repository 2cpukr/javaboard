"use strict";

// The prompt boxes of admin/ai-prompts.html, for each screen that asks the AIs something: every box is saved by itself
// (PUT prompts/{ai}), and a try asks all of them with the prompts as they stand in their boxes, saved or not (POST try);
// each AI's answer, or why there is none, comes under its prompt.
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
        for (const form of prompts) {
            const boxes = boxesOf(form);
            const name = form.querySelector("h3").textContent;
            window.adminApi.saveForm(form, {
                errors: form.querySelector("[role=alert]"),
                labels: { prompt: boxes.length > 1 ? "요약 프롬프트" : "프롬프트", detail: "자세히 보기 프롬프트" },
                send: () => request(`prompts/${form.dataset.ai}`, { method: "PUT", json: Object.fromEntries(boxes.map(box => [box.name, box.value])) }),
                done: `${name} 프롬프트를 저장했습니다.`
            });
            form.querySelector("[data-first-prompt]").addEventListener("click", () => {
                boxes.forEach(box => { box.value = box.dataset.first; });
                boxes[0].focus();
            });
        }

        function show(form, result) {
            const place = form.querySelector(".try-result");
            const write = (name, text) => {
                const line = place.querySelector(`.try-${name}`);
                line.textContent = text ?? "";
                line.hidden = !text;
            };
            write("source", result.source);
            write("seconds", result.seconds && `${result.seconds}초`);
            write("title", result.title);
            write("summary", result.summary);
            const lines = place.querySelector(".try-lines");
            lines.replaceChildren(...(result.lines ?? []).map(line => Object.assign(document.createElement("li"), { textContent: line })));
            lines.hidden = !result.lines?.length;
            write("failure", result.failure);
            place.hidden = false;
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
            prompts.forEach(form => { form.querySelector(".try-result").hidden = true; });
            try {
                const results = await request("try", {
                    method: "POST",
                    json: { ...tried(trying.elements), prompts: typed("prompt"), details: typed("detail") }
                });
                results.forEach(result => show(prompts.find(form => form.dataset.ai === result.ai), result));
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
            } finally {
                button.disabled = false;
                button.textContent = label;
            }
        });
    }
};

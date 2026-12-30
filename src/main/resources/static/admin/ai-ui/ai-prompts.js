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
        const prompts = [...document.querySelectorAll(".prompt-form")];
        for (const form of prompts) {
            const box = form.elements.prompt;
            window.adminApi.saveForm(form, {
                errors: form.querySelector("[role=alert]"),
                labels: { prompt: "프롬프트" },
                send: () => request(`prompts/${form.dataset.ai}`, { method: "PUT", json: { prompt: box.value } }),
                done: `${form.querySelector("h3").textContent} 프롬프트를 저장했습니다.`
            });
            form.querySelector("[data-first-prompt]").addEventListener("click", () => {
                box.value = box.dataset.first;
                box.focus();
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
                    json: { ...tried(trying.elements), prompts: Object.fromEntries(prompts.map(form => [form.dataset.ai, form.elements.prompt.value])) }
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

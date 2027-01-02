"use strict";

// When something begins and ends, chosen without the browser's own window for a date with its time, which has no button to
// finish with: 지금 바로 or a day and a time, and for the end a length (하루, 3일, 1주일, 한 달) or a day and a time, each a box
// that closes once chosen. Below them a sentence says from when until when.
// The form's own boxes startsAt and endsAt (datetime-local, "yyyy-MM-ddTHH:mm" on the site's clock) stay what is sent and
// hold what is chosen; they are only hidden, so without scripts they are filled in as they are. They stand in an element
// with
//   data-when        the site's time as the page was made
//   data-when-says   the end of the sentence ("투표를 받습니다")
//   data-when-open   an end that may stay open: its words ("내릴 때까지"); without it an empty end begins as a week from now
// window.javaboardWhen.start(root) begins with those in root (a form that is put on the page later), show(element) draws
// what a script wrote in the two boxes. A form is not sent while a chosen day is missing or the end is not after the start.
// The boxes made here have no name and are no part of the form, so nothing of them is sent, kept or compared.
window.javaboardWhen = (() => {
    const { dateOf, momentOf, clock, at, clockFrom } = window.javaboardMoments;
    const HOUR = 60 * 60 * 1000;
    const LENGTHS = { "하루": { days: 1 }, "3일": { days: 3 }, "1주일": { days: 7 }, "한 달": { months: 1 } };
    const FIRST = "1주일";
    const MINUTES = ["00", "10", "20", "30", "40", "50"];
    const shows = new WeakMap();
    let count = 0;

    function make(tag, className, values = {}, ...children) {
        const element = Object.assign(document.createElement(tag), { className, ...values });
        element.append(...children);
        return element;
    }

    /** Of no form: neither sent nor kept with it. */
    function apart(control) {
        control.setAttribute("form", "");
        return control;
    }

    function after(moment, { days = 0, months = 0 }) {
        const date = dateOf(moment);
        const day = date.getUTCDate();
        date.setUTCMonth(date.getUTCMonth() + months);
        if (date.getUTCDate() !== day) {
            date.setUTCDate(0); // The 31st a month on is the last day of a shorter month.
        }
        date.setUTCDate(date.getUTCDate() + days);
        return momentOf(date);
    }

    /** The full hour next to come. */
    const nextHour = moment => momentOf(Math.ceil(dateOf(moment).getTime() / HOUR) * HOUR);

    /** A day, an hour and minutes; changed() runs when one is chosen. */
    function dayAndTime(name, changed) {
        const day = apart(make("input", "when-box", { type: "date", max: "9998-12-31" }));
        const option = (value, text) => make("option", "", { value, textContent: text });
        const hour = apart(make("select", "when-box", {}, ...Array.from({ length: 24 }, (_, at) => String(at).padStart(2, "0"))
            .map(value => option(value, clock(`2000-01-01T${value}:00`)))));
        const minute = apart(make("select", "when-box", {}, ...MINUTES.map(value => option(value, `${value}분`))));
        day.setAttribute("aria-label", `${name} 날짜`);
        hour.setAttribute("aria-label", `${name} 시`);
        minute.setAttribute("aria-label", `${name} 분`);
        const row = make("div", "when-row", {}, day, hour, minute);
        row.addEventListener("input", event => {
            event.stopPropagation();
            changed();
        });
        return {
            row, day,
            value: () => day.value ? `${day.value}T${hour.value}:${minute.value}` : "",
            write(moment) {
                const [date, time] = moment.split("T");
                const [hours, minutes] = time.split(":");
                if (![...minute.options].some(one => one.value === minutes)) {
                    minute.append(option(minutes, `${minutes}분`)); // Stored to the minute, as 지금 is.
                }
                day.value = date;
                hour.value = hours;
                minute.value = minutes;
            }
        };
    }

    /** Two choices as radio buttons; the second one shows part. */
    function choice(words, part, changed) {
        const name = `when-${++count}`;
        const [plain, chosen] = words.map(word => {
            const button = apart(make("input", "when-radio", { type: "radio", name }));
            button.addEventListener("change", changed);
            return { button, label: make("label", "when-choice", {}, button, word) };
        });
        return {
            row: make("div", "when-row", {}, plain.label, chosen.label),
            isOn: () => chosen.button.checked,
            set(on) {
                (on ? chosen : plain).button.checked = true;
                part.hidden = !on;
            }
        };
    }

    function begin(box) {
        const now = clockFrom(box.dataset.when);
        const { whenSays: says, whenOpen: openWords } = box.dataset;
        const starts = box.querySelector("[name=startsAt]");
        const ends = box.querySelector("[name=endsAt]");
        const sentence = make("p", "when-says");
        sentence.setAttribute("aria-live", "polite");
        let writing = false;
        let length = null;

        function put(input, value) {
            if (input.value === value) {
                return;
            }
            writing = true;
            input.value = value;
            input.dispatchEvent(new Event("input", { bubbles: true }));
            input.dispatchEvent(new Event("change", { bubbles: true }));
            writing = false;
        }

        // The start.
        const startTime = dayAndTime("시작", () => { put(starts, startTime.value()); keepLength(); say(); });
        const startPart = make("div", "", {}, startTime.row);
        const later = choice(["지금 바로", "나중에 시작"], startPart, () => {
            later.set(later.isOn());
            if (later.isOn()) {
                startTime.write(`${after(now(), { days: 1 }).slice(0, 10)}T09:00`);
            }
            put(starts, later.isOn() ? startTime.value() : "");
            keepLength();
            say();
        });

        // The end.
        const lengths = make("div", "when-row", {}, ...Object.keys(LENGTHS).map(word => {
            const button = make("button", "when-length", { type: "button", textContent: word });
            button.addEventListener("click", () => { setLength(word); say(); });
            return button;
        }));
        const endTime = dayAndTime("끝", () => { markLength(null); put(ends, endTime.value()); say(); });
        const endPart = make("div", "when-end", {}, lengths, endTime.row);
        const closes = openWords ? choice([openWords, "끝나는 때 정하기"], endPart, () => {
            closes.set(closes.isOn());
            if (closes.isOn()) {
                setLength(FIRST);
            } else {
                markLength(null);
                put(ends, "");
            }
            say();
        }) : null;

        function markLength(word) {
            length = word;
            for (const button of lengths.children) {
                button.setAttribute("aria-pressed", String(button.textContent === word));
            }
        }

        function setLength(word) {
            markLength(word);
            const from = later.isOn() && starts.value ? starts.value : nextHour(now());
            endTime.write(after(from, LENGTHS[word]));
            put(ends, endTime.value());
        }

        /** A chosen length goes on from a start that changes. */
        function keepLength() {
            if (length) {
                setLength(length);
            }
        }

        /** What cannot be sent: why, and the box to go to. */
        function problem() {
            if (later.isOn() && !starts.value) {
                return ["시작하는 날짜를 골라 주세요.", startTime.day];
            }
            if ((closes?.isOn() ?? true) && !ends.value) {
                return ["끝나는 날짜를 골라 주세요.", endTime.day];
            }
            return ends.value && starts?.value && ends.value <= starts.value
                ? ["끝나는 때가 시작하는 때보다 뒤여야 합니다.", endTime.day] : null;
        }

        function say() {
            const wrong = problem()?.[0] ?? (ends.value && ends.value <= now() ? "끝나는 때가 이미 지났습니다." : null);
            sentence.classList.toggle("is-wrong", Boolean(wrong));
            const refused = problem()?.[1] ?? (wrong ? endTime.day : null);
            for (const { day } of [startTime, endTime]) {
                day.setAttribute("aria-invalid", String(day === refused));
            }
            const strong = text => make("strong", "", { textContent: text });
            sentence.replaceChildren(...(wrong ? [wrong] : [
                ...(later.isOn() ? [strong(at(starts.value, now())), "부터 "] : ["지금부터 "]),
                ...(ends.value ? [strong(at(ends.value, now())), "까지"] : [openWords]), ` ${says}.`]));
        }

        /** Draws what the two boxes hold. */
        function show() {
            const startsLater = Boolean(starts?.value) && starts.value > now();
            later.set(startsLater);
            if (startsLater) {
                startTime.write(starts.value);
            }
            closes?.set(Boolean(ends.value));
            markLength(null);
            if (ends.value) {
                endTime.write(ends.value);
            } else if (!closes) {
                setLength(FIRST);
            }
            say();
        }

        for (const [input, ...parts] of [[starts, later.row, startPart], [ends, ...(closes ? [closes.row] : []), endPart]]) {
            if (!input) {
                continue; // Only the end can change (a poll members have voted in).
            }
            const label = box.querySelector(`label[for="${input.id}"]`);
            label.id = `${input.id}-label`;
            label.removeAttribute("for");
            const group = make("div", "when-parts", {}, ...parts);
            group.setAttribute("role", "group");
            group.setAttribute("aria-labelledby", label.id);
            if (input.getAttribute("aria-invalid") === "true") {
                group.setAttribute("aria-describedby", `${input.id}-error`);
            }
            input.after(group);
            input.addEventListener("input", () => writing || show()); // What was typed is put back (stored-forms.js).
        }
        box.append(sentence);
        box.classList.add("when-ready");
        ends.form.addEventListener("submit", refuse, true);

        function refuse(event) {
            const [, day] = problem() ?? [];
            if (day && box.getClientRects().length) { // Not one that is hidden, as a notice's is while it is taken down.
                event.preventDefault();
                event.stopImmediatePropagation();
                say();
                day.focus();
            }
        }
        shows.set(box, show);
        show();
    }

    const start = root => root.querySelectorAll("[data-when]:not(.when-ready)").forEach(begin);
    start(document);
    return { start, show: box => shows.get(box)?.() };
})();

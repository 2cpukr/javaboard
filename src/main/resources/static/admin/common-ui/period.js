"use strict";

// The days something is shown (admin/period.html :: fields, in the banner and popup forms). A day without a time is the whole
// day: shown from its start, and the last day to its end. A moment is a text as the API takes it ("yyyy-MM-ddTHH:mm" on the
// site's clock, not this computer's), so moments compare as they are.
// adminPeriod.start(form, changed) is the period of a form (its data-now: the site's time as the page was made; its "active"
// box: whether it is shown at all). changed() runs when other days are chosen. It returns:
//   fill(startsAt, endsAt)   shows what is stored, "" or nothing for an open end
//   startsAt(), endsAt()     what is chosen, null for an open end
//   now(), begun()           the site's time, and whether the period has begun by then
//   problems()               what cannot be kept, by the box's name
//   when()                   "1월 1일(금)부터 1월 31일(일)까지"
//   never()                  why nothing will be seen, or null
// adminPeriod.say(line, period, {...}) writes above the save button (admin/dialogs :: sayingActions) what saving does, or did.
// adminPeriod.words are the days in short: day(moment, now), last(moment, now) the last day of what ends then, and
// month(from, to, now) when the two are a whole month (else null). at(moment, now) is a day always with its time.
// For a form that asks for one moment instead of a period (marketing-ui/marketing-edit.js):
//   adminPeriod.clock(form)       the site's time now, as a function
//   adminPeriod.halfFilled(box)   what is wrong with a day or time typed only in part, or null
//   adminPeriod.write(line, parts) puts texts, { strong } and { warning } into the line above the save button
(() => {
    const DAY = 24 * 60 * 60 * 1000;
    const WEEKDAYS = "일월화수목금토";
    const labels = { startsDay: "시작하는 날", startsTime: "시작하는 시각", endsDay: "끝나는 날", endsTime: "끝나는 시각" };

    const dateOf = moment => new Date(`${moment}Z`);
    const momentOf = time => new Date(time).toISOString().slice(0, 16);
    const midnight = moment => moment.endsWith("T00:00");
    const later = (day, days) => momentOf(dateOf(`${day}T00:00`).getTime() + days * DAY).slice(0, 10);

    // A day without its year is the next one of that name.
    function year(moment, now) {
        const nextYear = `${Number(now.slice(0, 4)) + 1}${now.slice(4)}`;
        return moment >= now.slice(0, 10) && moment < nextYear ? "" : `${Number(moment.slice(0, 4))}년 `;
    }

    const day = (moment, now) => `${year(moment, now)}${Number(moment.slice(5, 7))}월 ${Number(moment.slice(8, 10))}일`;
    const weekday = (moment, now) => `${day(moment, now)}(${WEEKDAYS[dateOf(moment).getUTCDay()]})`;

    function clock(moment) {
        const [hours, minutes] = moment.slice(11).split(":").map(Number);
        const hour = hours < 12 ? `오전 ${hours}시` : hours === 12 ? "낮 12시" : `오후 ${hours - 12}시`;
        return minutes ? `${hour} ${minutes}분` : hour;
    }

    const first = (moment, now, name) => midnight(moment) ? name(moment, now) : `${name(moment, now)} ${clock(moment)}`;
    const last = (moment, now, name) =>
        midnight(moment) ? name(`${later(moment.slice(0, 10), -1)}T00:00`, now) : first(moment, now, name);

    function month(from, to, now) {
        const next = dateOf(from);
        next.setUTCMonth(next.getUTCMonth() + 1);
        return from.endsWith("-01T00:00") && to === momentOf(next) ? `${year(from, now)}${Number(from.slice(5, 7))}월` : null;
    }

    // A box half filled in has no value, as an empty one: only the browser knows them apart (badInput).
    function halfFilled({ validity, type }) {
        return validity.badInput ? type === "date" ? "날짜를 끝까지 적어 주세요." : "시각을 끝까지 적어 주세요."
            : validity.rangeUnderflow || validity.rangeOverflow ? "연도를 네 자리로 적어 주세요." : null;
    }

    function clockOf(form) {
        const opened = Date.now();
        return () => momentOf(dateOf(form.dataset.now).getTime() + Date.now() - opened);
    }

    function start(form, changed) {
        const box = form.querySelector("[data-period]");
        const button = box.querySelector("[data-period-times]");
        const fields = form.elements;
        const now = clockOf(form);
        const startsAt = () => fields.startsDay.value ? `${fields.startsDay.value}T${fields.startsTime.value || "00:00"}` : null;
        const endsAt = () => !fields.endsDay.value ? null
            : fields.endsTime.value ? `${fields.endsDay.value}T${fields.endsTime.value}` : `${later(fields.endsDay.value, 1)}T00:00`;
        const begun = () => startsAt() === null || startsAt() <= now();

        function showTimes(shown) {
            box.querySelectorAll("[data-period-time]").forEach(one => { one.hidden = !shown; });
            button.setAttribute("aria-expanded", String(shown));
            button.textContent = shown ? "날짜만 정하기" : "시각까지 정하기";
        }

        function fill(from, to) {
            const wholeDay = to && midnight(to);
            fields.startsDay.value = from ? from.slice(0, 10) : "";
            fields.startsTime.value = !from || midnight(from) ? "" : from.slice(11, 16);
            fields.endsDay.value = !to ? "" : wholeDay ? later(to.slice(0, 10), -1) : to.slice(0, 10);
            fields.endsTime.value = !to || wholeDay ? "" : to.slice(11, 16);
            showTimes(Boolean(fields.startsTime.value || fields.endsTime.value));
        }

        function problems() {
            const found = {};
            for (const name of Object.keys(labels)) {
                const problem = halfFilled(fields[name]);
                if (problem) {
                    found[name] = problem;
                }
            }
            if (fields.startsTime.value && !fields.startsDay.value) {
                found.startsDay ??= "시각을 적었으면 날짜도 적어 주세요.";
            }
            if (fields.endsTime.value && !fields.endsDay.value) {
                found.endsDay ??= "시각을 적었으면 날짜도 적어 주세요.";
            }
            if (!Object.keys(found).length && startsAt() && endsAt() && endsAt() <= startsAt()) {
                if (fields.startsDay.value === fields.endsDay.value) {
                    found.endsTime = "시작하는 시각보다 뒤여야 합니다.";
                } else {
                    found.endsDay = "시작하는 날보다 앞일 수 없습니다.";
                }
            }
            return found;
        }

        const never = () => !fields.active.checked ? "\"사이트에 보이기\"를 꺼서 저장해도 보이지 않습니다."
            : endsAt() !== null && endsAt() <= now() ? "끝나는 날이 지나서 저장해도 보이지 않습니다." : null;

        button.addEventListener("click", () => {
            const shown = button.getAttribute("aria-expanded") !== "true";
            showTimes(shown);
            if (shown) {
                fields.startsTime.focus();
            } else {
                fields.startsTime.value = fields.endsTime.value = "";
                box.dispatchEvent(new Event("input", { bubbles: true })); // As if they had been emptied by hand.
            }
        });
        // Nothing is said of a box still being filled in: a year is typed digit by digit.
        box.addEventListener("input", event => !event.target.validity?.rangeUnderflow && changed());
        box.addEventListener("focusout", changed);

        return {
            fill, startsAt, endsAt, now, begun, problems, never,
            when: () => `${begun() ? "지금" : first(startsAt(), now(), weekday)}부터 `
                + (endsAt() ? `${last(endsAt(), now(), weekday)}까지` : "끌 때까지 계속")
        };
    }

    function part(tag, className, text) {
        const one = document.createElement(tag);
        one.className = className;
        one.textContent = text;
        return one;
    }

    function write(line, parts) {
        const nodes = parts.map(one => one.strong ? part("strong", "font-semibold text-slate-900", one.strong)
            : one.warning ? part("span", "block font-semibold text-amber-800", one.warning) : one);
        if (line.textContent !== nodes.map(one => one.textContent ?? one).join("")) {
            line.replaceChildren(...nodes); // Read out by screen readers: only when it says something else.
        }
    }

    // "저장하면 1월 1일(금)부터 1월 31일(일)까지 첫 화면 맨 위에 나옵니다."
    //   where  the end of that sentence
    //   never  why it will not be seen there, said instead (null: it will)
    //   also   what else to know, below it, each on its line
    //   saved  it was saved as it is here: "저장했습니다. 1월 1일(금)부터 ... 나옵니다."
    function say(line, period, { where, never = null, also = [], saved = false }) {
        const [name, problem] = Object.entries(period.problems())[0] ?? [];
        const instead = problem ? `${labels[name]}: ${problem}` : period.never() ?? never;
        const warning = text => ({ warning: text });
        const parts = saved ? [{ strong: "저장했습니다." }, " ",
                instead ? warning(instead.replace("저장해도 ", "")) : `${period.when()} ${where}`]
            : instead ? [warning(instead)] : ["저장하면 ", { strong: period.when() }, ` ${where}`];
        write(line, instead ? parts : [...parts, ...also.map(warning)]);
    }

    window.adminPeriod = {
        start, say, labels, halfFilled, write, clock: clockOf,
        words: {
            day: (moment, now) => first(moment, now, day), last: (moment, now) => last(moment, now, day), month,
            at: (moment, now) => `${weekday(moment, now)} ${clock(moment)}`
        }
    };
})();

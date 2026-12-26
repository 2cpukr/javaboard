"use strict";

// What else is booked in the place of the banner being made while it runs (admin/banners.html), told before it is saved.
// Nothing is refused: a place shows one banner at a time, so they take turns by their shares, or the first in order stays.
// bannerBooking.of(mine, others, { turns, phones, now }) returns
//   line            what to know before saving, or null
//   shares          how often each shows, for each stretch of days with the same banners
//   ahead(screen)   the banner that shows on the screen ("PC", "MOBILE") instead of this one meanwhile, where the first stays
// A banner is { name, from, to (moments of common-ui/period.js; to FOREVER: open), device, type, share }; another one also says
// whether it stands first (before mine) and is still scheduled. turns: the place's banners take turns; phones: phones show the place.
(() => {
    const FOREVER = "9999-12-31T23:59";
    const SCREENS = { PC: "PC", MOBILE: "모바일" };

    const shows = (banner, screen) => banner.device === "ALL" || banner.device === screen;
    const part = (share, banners) => `${Math.round(100 * share / (banners.reduce((sum, one) => sum + one.share, 0) || 1))}%`;

    function names(banners) {
        const told = banners.slice(0, 3).map(one => one.name).join(", ");
        return banners.length > 3 ? `${told} 외 ${banners.length - 3}개` : told;
    }

    // The days of mine cut where another begins or ends: [{ from, to, beside: the others then }].
    function stretches(mine, others) {
        const edges = [...new Set([mine.from, mine.to, ...others.flatMap(one => [one.from, one.to])])]
            .filter(edge => mine.from <= edge && edge <= mine.to).sort();
        return edges.slice(1).map((to, at) => ({
            from: edges[at], to, beside: others.filter(one => one.from <= edges[at] && one.to >= to)
        }));
    }

    function daysOf({ from, to }, alone, now) {
        const { day, last, month } = window.adminPeriod.words;
        const whole = month(from, to, now);
        return whole ? `${whole}에는 `
            : alone ? ""
            : to === FOREVER ? `${day(from, now)}부터는 `
            : from === now ? `${last(to, now)}까지는 `
            : `${day(from, now)}~${last(to, now)}에는 `;
    }

    function sharesOf(mine, stretch) {
        const all = [mine, ...stretch.beside];
        return stretch.beside.length ? all.map(one => `${one === mine ? "이 배너" : one.name} ${part(one.share, all)}`).join(", ")
            : "이 배너만";
    }

    function takingTurns(mine, met, screens, now) {
        const plans = screens.map(screen => stretches(mine, met.filter(one => shows(one, screen))));
        const texts = plans.map(plan =>
            plan.map(stretch => daysOf(stretch, plan.length === 1, now) + sharesOf(mine, stretch)).join(". "));
        const same = new Set(texts).size === 1;
        const always = same && plans[0].length === 1;
        const ratio = !always ? "" : met.length === 1 && met[0].share === mine.share ? "(반반)" : `(이 배너 ${part(mine.share, [mine, ...met])})`;
        return {
            how: `${plans.some(plan => plan.length > 1) ? "겹치는 동안 " : ""}번갈아 나옵니다${ratio}.`,
            shares: `번갈아 하나씩 나옵니다. ${same ? texts[0] : texts.map((text, at) => `${SCREENS[screens[at]]}: ${text}`).join(" / ")}`
        };
    }

    // An AdSense unit in front leaves members' pages and the app to the next image.
    const covers = (front, behind) => front.type === "IMAGE" || behind.type !== "IMAGE";

    function of(mine, others, { turns, phones, now }) {
        const screens = Object.keys(SCREENS).filter(screen => shows(mine, screen) && (screen === "PC" || phones));
        const met = others.filter(one => one.from < mine.to && mine.from < one.to && screens.some(screen => shows(one, screen)));
        const told = (banners, before, how) => `이 기간에 ${before}${names(banners)}도 `
            + `${banners.every(one => one.scheduled) ? "예약되어 있어" : "있어"} ${how}`;
        if (turns) {
            const { how, shares } = met.length ? takingTurns(mine, met, screens, now)
                : { shares: "이 기간에 이 자리에는 이 배너만 나옵니다." };
            return { line: met.length ? told(met, "", how) : null, shares, ahead: () => null };
        }
        const ahead = met.filter(one => one.first && covers(one, mine));
        const behind = met.filter(one => !one.first && covers(mine, one));
        return {
            line: ahead.length ? told(ahead, "순서가 앞인 ", "겹치는 동안 이 배너는 가려집니다.")
                : behind.length ? told(behind, "", "겹치는 동안 순서가 앞인 이 배너만 나옵니다.") : null,
            shares: "",
            ahead: screen => ahead.find(one => shows(one, screen)) ?? null
        };
    }

    window.bannerBooking = { of, FOREVER };
})();

"use strict";

// Days and times in words, for forms that say when something begins and ends (site-ui/when-pick.js, admin period.js).
// A moment is a text as the server takes it ("yyyy-MM-ddTHH:mm" on the site's clock, not this computer's), so moments
// compare as they are.
//   day(moment, now), weekday(moment, now)  "1월 2일", "1월 2일(토)", with the year when it is not the next one of that name
//   clock(moment)                           "오후 8시 30분"
//   at(moment, now)                         "1월 2일(토) 오후 8시 30분"
//   year(moment, now)                       "2028년 " or nothing
//   clockFrom(now)                          the site's time as it goes on from the moment the page was made, as a function
//   dateOf(moment), momentOf(time)          to count with
window.javaboardMoments = (() => {
    const WEEKDAYS = "일월화수목금토";
    const dateOf = moment => new Date(`${moment}Z`);
    const momentOf = time => new Date(time).toISOString().slice(0, 16);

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

    function clockFrom(now) {
        const opened = Date.now();
        return () => momentOf(dateOf(now).getTime() + Date.now() - opened);
    }

    return { dateOf, momentOf, year, day, weekday, clock, at: (moment, now) => `${weekday(moment, now)} ${clock(moment)}`, clockFrom };
})();

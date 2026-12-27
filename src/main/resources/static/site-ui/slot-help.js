// How to allow this site in an ad blocker, by browser, in a small box under the pressed link: the visitor's own browser is
// open first. Loaded by slots.js only when the link is pressed. The steps are those of each maker's own help page or
// screens (December 2026); what could not be confirmed there is left out.

const EXTENSIONS = {
    steps: [
        ["AdBlock", "아이콘 → “이 사이트에서 일시 중지”"],
        ["Adblock Plus", "아이콘 → 맨 위 스위치 끄기 → 새로 고침"],
        ["uBlock Origin", "아이콘 → 큰 전원 단추 → 새로 고침"],
        ["다른 차단기", "아이콘 → 이 사이트에서 끄기 → 새로 고침"]
    ],
    note: "아이콘은 주소창 오른쪽에 있습니다. 안 보이면 퍼즐 조각 모양을 먼저 누르세요."
};

const BROWSERS = {
    "크롬": EXTENSIONS,
    "엣지": EXTENSIONS,
    "웨일": EXTENSIONS,
    "브레이브": {
        steps: [["1", "주소창 오른쪽의 사자 아이콘을 누릅니다."], ["2", "맨 위 스위치를 끕니다. 이 사이트에만 적용됩니다."]]
    },
    "파이어폭스": {
        steps: [...EXTENSIONS.steps, ["확장이 없으면", "주소창 왼쪽 방패 아이콘 → 추적 방지 끄기"]],
        note: EXTENSIONS.note
    },
    "사파리": {
        steps: [
            ["아이폰", "주소창 왼쪽 단추 → “콘텐츠 차단기 끄기”"],
            ["맥", "주소창을 오른쪽 클릭 → 이 웹사이트 설정 → 콘텐츠 차단기 체크 끄기"]
        ]
    },
    "삼성 인터넷": {
        steps: [["1", "메뉴 → “광고 차단기”를 누릅니다."], ["2", "켜져 있는 차단기의 스위치를 끕니다."]],
        note: "이 스위치는 모든 사이트에 함께 적용됩니다."
    }
};

/** In this order: the others say Chrome or Safari too. */
const NAMED = [[/SamsungBrowser/, "삼성 인터넷"], [/Whale/, "웨일"], [/Edg/, "엣지"], [/Firefox|FxiOS/, "파이어폭스"],
    [/Chrome|CriOS/, "크롬"]];

const mine = () => navigator.brave ? "브레이브"
    : NAMED.find(([word]) => word.test(navigator.userAgent))?.[1] ?? "사파리";

function make(tag, className, text = "") {
    const element = document.createElement(tag);
    element.className = className;
    element.textContent = text;
    return element;
}

function button(text, press) {
    const element = make("button", "slot-help-button", text);
    element.type = "button";
    element.addEventListener("click", press);
    return element;
}

export function open(link) {
    const box = make("dialog", "slot-help");
    const inside = make("div", "slot-help-inside");
    const title = make("h2", "slot-help-title", "광고 차단 해제 방법");
    title.id = "slot-help-title";
    box.setAttribute("aria-labelledby", title.id);
    const top = make("div", "slot-help-top");
    top.append(title, button("닫기", () => box.close()));
    const names = make("div", "slot-help-names");
    const steps = make("div", "slot-help-steps");

    function show(name) {
        for (const choice of names.children) {
            choice.setAttribute("aria-pressed", choice.textContent === name);
        }
        const {steps: rows, note} = BROWSERS[name];
        const list = make("dl", "slot-help-list");
        for (const [what, how] of rows) {
            const row = make("div", what.length === 1 ? "slot-help-row is-numbered" : "slot-help-row");
            row.append(make("dt", "", what), make("dd", "", how));
            list.append(row);
        }
        steps.replaceChildren(list, ...(note ? [make("p", "slot-help-note", note)] : []));
    }

    const first = mine();
    for (const name of [first, ...Object.keys(BROWSERS).filter(other => other !== first)]) {
        names.append(button(name, () => show(name)));
    }
    show(first);
    inside.append(top, names, steps,
        make("p", "slot-help-note", "회원은 마이페이지에서 구글 광고를 한 화면에 하나만 보게 고를 수 있습니다."));
    box.append(inside);

    // The box itself has no edge: a press on it and not inside is one beside it.
    box.addEventListener("click", event => event.target === box && box.close());
    box.addEventListener("close", () => box.remove());
    document.body.append(box);
    const at = link.getBoundingClientRect();
    box.style.setProperty("--help-top", `${window.scrollY + at.bottom + 8}px`);
    box.style.setProperty("--help-left", `${at.left}px`);
    box.showModal();
    names.firstElementChild.focus({preventScroll: true});
    box.scrollIntoView({block: "nearest"});
}

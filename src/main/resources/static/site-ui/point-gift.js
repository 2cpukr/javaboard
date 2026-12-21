// 포인트 선물하기 (my/point-gift.html): as the giver types, shows what leaves their points: the gift, the fee
// (data-fee-percent, rounded down as on the server) and, with a message, the message's cost (data-message-cost), and
// warns when that is more than they have (data-balance).
(() => {
    const form = document.querySelector("form.point-gift");
    const amount = form?.querySelector("input[name=points]");
    const message = form?.querySelector("input[name=message]");
    const total = form?.querySelector(".point-gift-total");
    if (!amount || !total) {
        return;
    }
    const percent = Number(form.dataset.feePercent) || 0;
    const messageCost = Number(form.dataset.messageCost) || 0;
    const balance = Number(form.dataset.balance) || 0;
    const number = value => value.toLocaleString("ko-KR");
    const update = () => {
        const points = Math.floor(Number(amount.value));
        if (!points || points < 1) {
            total.hidden = true;
            return;
        }
        const fee = Math.floor(points * percent / 100);
        const sending = messageCost > 0 && message && message.value.trim() !== "";
        const paid = points + fee + (sending ? messageCost : 0);
        const parts = [];
        if (fee > 0) {
            parts.push(`수수료 ${number(fee)}점`);
        }
        if (sending) {
            parts.push(`쪽지 ${number(messageCost)}점`);
        }
        total.textContent = `받는 회원 +${number(points)}점, 내 포인트 −${number(paid)}점`
            + (parts.length ? ` (${parts.join(", ")} 포함)` : "");
        if (paid > balance) {
            total.textContent += ` · ${number(paid - balance)}점 모자랍니다`;
        }
        total.classList.toggle("text-rose-700", paid > balance);
        total.classList.toggle("text-slate-600", paid <= balance);
        total.hidden = false;
    };
    amount.addEventListener("input", update);
    message?.addEventListener("input", update);
    update();
})();

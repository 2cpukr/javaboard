"use strict";

// The Turnstile check pages (templates/challenge.html, templates/app/challenge.html): Cloudflare's widget calls this once
// it passes, and the form (with the widget's cf-turnstile-response field) goes back to the server.
window.javaboardTurnstilePassed = () => {
    document.querySelector("#challenge-form")?.requestSubmit();
};

// In the member app: the ticket of a check that passed goes to the app, through the channel its web view opens.
{
    const ticket = document.querySelector("[data-human-ticket]")?.dataset.humanTicket;
    if (ticket && window.JavaboardApp) window.JavaboardApp.postMessage(JSON.stringify({ type: "human", ticket }));
}

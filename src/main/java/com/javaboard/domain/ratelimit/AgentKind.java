package com.javaboard.domain.ratelimit;

/** What kind of client went over a limit, by its User-Agent (anyone can write anything there, so only a hint). */
public enum AgentKind {
    /** A script or a tool (python-requests, curl), or nothing named. */
    PROGRAM,
    /** A search engine's or another service's robot. */
    ROBOT,
    /** One browser, or the member app. */
    BROWSER,
    /** Several browsers at one address: often a company or a school whose people share it. */
    BROWSERS
}

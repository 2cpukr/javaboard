/**
 * The trial: a downloaded jar run with no database settings (no .env, no SPRING_DATASOURCE_URL, not prod) on an H2
 * file, asking for the first super administrator (TrialMode, TrialWelcome). Kept in this one package so it can be
 * removed in one go.
 *
 * <p>To remove the trial:
 * <ol>
 *   <li>delete this package and {@code src/test/java/com/javaboard/trial};</li>
 *   <li>delete {@code templates/fragments/trial.html} and its {@code fragments/trial :: notice} line in
 *       {@code layouts/default.html} and {@code layouts/narrow.html};</li>
 *   <li>delete the {@code TrialMode.startIfApplies(args)} line and its import in {@code JavaboardApplication};</li>
 *   <li>delete {@code runtimeOnly 'com.h2database:h2'} in build.gradle (H2 stays for the tests);</li>
 *   <li>delete the trial parts of README "체험판", INSTALL, docs/FEATURES.md "Trial" and docs/LICENSES.md (H2).</li>
 * </ol>
 */
package com.javaboard.trial;

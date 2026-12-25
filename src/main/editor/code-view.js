// The code in a post: a button that copies it, and its words in colors. Built into site-ui/code-view.js
// (scripts/build-editor.sh), which only a post with code loads. The language is guessed (highlight.js); what looks like
// none of these stays plain, and so does a very long one.
import hljs from 'highlight.js/lib/core';
import bash from 'highlight.js/lib/languages/bash';
import cpp from 'highlight.js/lib/languages/cpp';
import dockerfile from 'highlight.js/lib/languages/dockerfile';
import ini from 'highlight.js/lib/languages/ini';
import java from 'highlight.js/lib/languages/java';
import javascript from 'highlight.js/lib/languages/javascript';
import json from 'highlight.js/lib/languages/json';
import nginx from 'highlight.js/lib/languages/nginx';
import php from 'highlight.js/lib/languages/php';
import python from 'highlight.js/lib/languages/python';
import sql from 'highlight.js/lib/languages/sql';
import xml from 'highlight.js/lib/languages/xml';
import yaml from 'highlight.js/lib/languages/yaml';

const LANGUAGES = { bash, cpp, dockerfile, ini, java, javascript, json, nginx, php, python, sql, xml, yaml };
const LONGEST = 20_000;
/** How sure the guess must be: a command is often a word or two. Without CSS, which log lines and options look like. */
const isSure = ({ language, relevance }) => relevance >= (language === 'bash' ? 1 : 2);
const DONE_MS = 2_000;
/** 24 by 24 lines, from Lucide (ISC). */
const COPY = 'M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2zM4 16a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2';
const DONE = 'M20 6L9 17l-5-5';

Object.entries(LANGUAGES).forEach(([name, language]) => hljs.registerLanguage(name, language));

function color(code) {
    const text = code.textContent;
    if (text.length > LONGEST) return;
    const guess = hljs.highlightAuto(text);
    // Made by highlight.js from the text, which it escapes.
    if (isSure(guess)) code.innerHTML = guess.value;
}

function copyButton(code) {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'rich-code-copy';
    const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('class', 'rich-icon');
    svg.setAttribute('aria-hidden', 'true');
    const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    svg.append(path);
    button.append(svg);
    function say(shape, name) {
        path.setAttribute('d', shape);
        button.title = name;
        button.setAttribute('aria-label', name);
        button.classList.toggle('is-done', shape === DONE);
    }
    say(COPY, '코드 복사');
    let back = 0;
    button.addEventListener('click', async () => {
        try {
            await window.javaboardCopy(code.textContent);
        } catch (e) {
            window.javaboardToast('복사하지 못했습니다. 직접 선택해 복사해 주세요.', button);
            return;
        }
        window.javaboardToast('복사했습니다.', button);
        say(DONE, '복사했습니다');
        clearTimeout(back);
        back = setTimeout(() => say(COPY, '코드 복사'), DONE_MS);
    });
    return button;
}

for (const block of document.querySelectorAll('.article-content pre')) {
    const code = block.querySelector('code');
    if (!code) continue;
    const frame = document.createElement('div');
    frame.className = 'rich-code';
    block.replaceWith(frame);
    frame.append(block, copyButton(code));
    color(code);
}

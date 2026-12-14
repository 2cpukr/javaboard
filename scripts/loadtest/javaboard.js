// javaboard 부하 테스트(k6). 사용법은 같은 폴더의 README.md.
//
//   k6 run -e BASE_URL=http://127.0.0.1:8080 -e MEMBER_PASSWORD=... scripts/loadtest/javaboard.js
//
// 세 무리가 함께 돕니다.
//   readers  비회원: 홈 → 게시판 목록(앞쪽 쪽이 많고 가끔 깊은 쪽) → 글 보기 → 가끔 댓글 다음 쪽
//   searchers 비회원: 사이트 검색, 게시판 안 검색
//   members  회원: 로그인(VU마다 한 번) → 목록·글 보기 → 일정 비율로 댓글·글 쓰기
// 숫자는 -e 로 바꿉니다: PEAK(최대 동시 사용자, 기본 200), RAMP(단계 길이, 기본 1m), BOARDS(기본 lt_free,lt_qna,lt_tips),
// MEMBERS(테스트 회원 수, 기본 10000), WRITE_RATIO(회원 한 번 돌 때 글 쓰기 확률, 기본 0.05),
// COMMENT_RATIO(댓글 쓰기 확률, 기본 0.2), THINK(요청 사이 쉬는 초, 기본 1).
import http from 'k6/http';
import { check, sleep } from 'k6';
import { parseHTML } from 'k6/html';

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const BOARDS = (__ENV.BOARDS || 'lt_free,lt_qna,lt_tips').split(',');
const PEAK = parseInt(__ENV.PEAK || '200', 10);
const RAMP = __ENV.RAMP || '1m';
const MEMBERS = parseInt(__ENV.MEMBERS || '10000', 10);
const WRITE_RATIO = parseFloat(__ENV.WRITE_RATIO || '0.05');
const COMMENT_RATIO = parseFloat(__ENV.COMMENT_RATIO || '0.2');
const THINK = parseFloat(__ENV.THINK || '1');
const PASSWORD = __ENV.MEMBER_PASSWORD;
const WORDS = ['자바', '스프링', '서버', '게시판', '질문', '오류', '성능', '캐시', '리눅스', '도커', '보안', '후기',
    '노트북', '모니터', '백업', '클라우드', '배포', '코드'];
const UA = 'Mozilla/5.0 (X11; Linux x86_64) javaboard-loadtest/1.0';

// 사용자 비율(단계마다 같은 비율로 늘림): READ_SHARE 읽기(기본 0.7), SEARCH_SHARE 검색(0.1), MEMBER_SHARE 회원(0.2).
// 0 이면 그 무리는 돌지 않습니다(예: 검색 없이 재기 SEARCH_SHARE=0).
const SHARES = {
    readers: parseFloat(__ENV.READ_SHARE || '0.7'),
    searchers: parseFloat(__ENV.SEARCH_SHARE || '0.1'),
    members: parseFloat(__ENV.MEMBER_SHARE || '0.2'),
};

function stages(share) {
    const peak = Math.max(1, Math.round(PEAK * share));
    return [
        { duration: RAMP, target: Math.max(1, Math.round(peak * 0.25)) },
        { duration: RAMP, target: Math.max(1, Math.round(peak * 0.5)) },
        { duration: RAMP, target: peak },
        { duration: RAMP, target: peak },
        { duration: '20s', target: 0 },
    ];
}

export const options = {
    scenarios: Object.fromEntries(Object.entries({
        readers: { executor: 'ramping-vus', exec: 'reader', startVUs: 1, stages: stages(SHARES.readers), gracefulRampDown: '10s' },
        searchers: { executor: 'ramping-vus', exec: 'searcher', startVUs: 1, stages: stages(SHARES.searchers), gracefulRampDown: '10s' },
        members: { executor: 'ramping-vus', exec: 'member', startVUs: 1, stages: stages(SHARES.members), gracefulRampDown: '10s' },
    }).filter(([name]) => SHARES[name] > 0)),
    thresholds: {
        http_req_failed: ['rate<0.01'],
        'http_req_duration{name:list}': ['p(95)<500'],
        'http_req_duration{name:view}': ['p(95)<500'],
        'http_req_duration{name:search}': ['p(95)<1500'],
        'http_req_duration{name:write}': ['p(95)<1000'],
        'http_req_duration{name:comment}': ['p(95)<1000'],
    },
    summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
    userAgent: UA,
    noCookiesReset: true, // 회원 VU는 처음 한 번 로그인한 세션을 계속 씁니다.
};

function pick(list) {
    return list[Math.floor(Math.random() * list.length)];
}

// 앞쪽이 많고 가끔 깊은 쪽(검색 로봇·오래된 글 찾기).
function listPage() {
    const r = Math.random();
    if (r < 0.7) return 1 + Math.floor(Math.random() * 3);
    if (r < 0.95) return 4 + Math.floor(Math.random() * 47);
    return 51 + Math.floor(Math.random() * 4000);
}

function report(res, name) {
    if (!__ENV.DEBUG) return;
    const body = res.body || '';
    const error = /-error"[^>]*>([^<]+)|role="alert"[^>]*>\s*<p[^>]*>([^<]+)/.exec(body);
    console.warn(`${name} ${res.status} ${res.request.url} ${error ? (error[1] || error[2]).trim() : body.substring(0, 120)}`);
}

function get(path, name) {
    const res = http.get(BASE + path, { tags: { name } });
    if (!check(res, { [`${name} 200`]: (r) => r.status === 200 })) report(res, name);
    return res;
}

function articleLinks(res, board) {
    const links = [];
    const re = new RegExp(`href="/boards/${board}/(\\d+)[?"]`, 'g');
    let m;
    while ((m = re.exec(res.body || '')) !== null) links.push(m[1]);
    return links;
}

function csrf(res) {
    return parseHTML(res.body || '').find('input[name=_csrf]').first().attr('value');
}

function browse() {
    const board = pick(BOARDS);
    const list = get(`/boards/${board}?page=${listPage()}`, 'list');
    sleep(THINK);
    const ids = articleLinks(list, board);
    if (ids.length === 0) return null;
    const id = pick(ids);
    const view = get(`/boards/${board}/${id}`, 'view');
    sleep(THINK);
    return { board, id, view };
}

export function reader() {
    if (Math.random() < 0.2) {
        get('/', 'home');
        sleep(THINK);
    }
    const seen = browse();
    if (seen && Math.random() < 0.1) {
        get(`/boards/${seen.board}/${seen.id}?cpage=2`, 'view');
        sleep(THINK);
    }
}

export function searcher() {
    const q = Math.random() < 0.5 ? pick(WORDS) : `${pick(WORDS)} ${pick(WORDS)}`;
    if (Math.random() < 0.5) {
        get(`/search?q=${encodeURIComponent(q)}`, 'search');
    } else {
        get(`/boards/${pick(BOARDS)}?field=TITLE_CONTENT&q=${encodeURIComponent(q)}`, 'search');
    }
    sleep(THINK * 2);
}

function signIn() {
    const username = `lt_user_${1 + ((__VU * 7919) % MEMBERS)}`;
    const form = get('/login', 'login-form');
    const res = http.post(`${BASE}/login`, { username, password: PASSWORD, _csrf: csrf(form) },
        { tags: { name: 'login' }, redirects: 0 });
    const ok = check(res, { 'login redirect': (r) => r.status === 302 && !(r.headers.Location || '').includes('error') });
    return ok;
}

let signedIn = false;

export function member() {
    if (!PASSWORD) {
        throw new Error('MEMBER_PASSWORD 가 필요합니다(setup.sh 에서 정한 테스트 회원 비밀번호).');
    }
    if (!signedIn) {
        signedIn = signIn();
        if (!signedIn) {
            sleep(5);
            return;
        }
    }
    const seen = browse();
    if (seen && Math.random() < COMMENT_RATIO) {
        const res = http.post(`${BASE}/boards/${seen.board}/${seen.id}/comments`,
            { content: `부하 테스트 댓글 ${pick(WORDS)} ${Date.now()}`, _csrf: csrf(seen.view) },
            { tags: { name: 'comment' }, redirects: 0 });
        if (!check(res, { 'comment saved': (r) => r.status === 302 })) report(res, 'comment');
        sleep(THINK);
    }
    if (Math.random() < WRITE_RATIO) {
        const board = pick(BOARDS);
        const form = get(`/boards/${board}/write`, 'write-form');
        sleep(THINK * 3);
        const res = http.post(`${BASE}/boards/${board}/write`,
            { title: `부하 테스트 ${pick(WORDS)} ${pick(WORDS)}`, content: `${pick(WORDS)} `.repeat(80), _csrf: csrf(form) },
            { tags: { name: 'write' }, redirects: 0 });
        if (!check(res, { 'article saved': (r) => r.status === 302 })) report(res, 'write');
        sleep(THINK);
    }
}

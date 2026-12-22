-- The search count limit (search.count_limit) starts at 500 instead of 1000 and now also holds for a search on one board.
-- The initializer stored the old default on every site, so a site still on it moves to the new one; any other value stays.
UPDATE site_settings SET setting_value = '500' WHERE setting_key = 'search.count_limit' AND setting_value = '1000';
UPDATE site_settings SET description = '게시판 검색과 사이트 검색에서 게시판마다 결과를 몇 개까지 셀지 (넘으면 "500+"처럼 표시하고 마지막 쪽의 "더 찾기"로 이어 찾음, 0이면 모두 셈, 0~100000)'
WHERE setting_key = 'search.count_limit';

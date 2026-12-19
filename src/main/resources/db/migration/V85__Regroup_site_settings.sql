-- 환경설정 다시 분류(사용자 요청 2026-12-19: 기능·관심별로, SettingGroups). 설정 그룹은 처음 시작할 때 한 번 만들어지므로
-- 이미 있는 사이트도 새 분류를 받도록 그룹 배치를 비웁니다. 다음 시작에 SiteSettingInitializer가 그룹이 없는 것을 보고
-- 시스템 설정을 새 그룹(SettingGroups.ORDER 순서)에 다시 넣습니다. 관리자가 직접 만든 설정은 미분류로 갑니다.
-- 설정 값은 바뀌지 않습니다.
UPDATE site_settings SET group_id = NULL, sort_order = 0;
DELETE FROM site_setting_groups;

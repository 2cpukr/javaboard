-- How large a picture of the web editor may be is one setting for the whole site now (editor.image_max_mb, on the web editor
-- screen), no longer each board's (user decision 2027-01-01). A site starts with its limit of one file, above which no
-- picture was taken so far, beside the editor's other settings; a new site has no rows yet and gets the default.
INSERT INTO site_settings (setting_key, setting_value, value_type, description, updated_at, group_id, sort_order)
SELECT 'editor.image_max_mb', files.setting_value, files.value_type, '웹편집기로 넣는 사진 한 장의 최대 크기(MB)',
       files.updated_at, editor.group_id, editor.sort_order
FROM site_settings files, site_settings editor
WHERE files.setting_key = 'attachment.max_file_mb' AND editor.setting_key = 'editor.features';

ALTER TABLE boards DROP CONSTRAINT ck_boards_editor_image_size;
ALTER TABLE boards DROP COLUMN editor_image_max_kb;

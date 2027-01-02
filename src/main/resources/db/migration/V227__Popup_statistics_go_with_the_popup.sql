-- Deleting a popup deletes its statistics too (사용자 결정 2027-01-02; V135 kept them). What is left of popups deleted
-- before goes as well, and the daily counts point at their popup again. Banners stay as V135 has them.
DELETE FROM popup_daily_stats WHERE popup_id NOT IN (SELECT id FROM popups);
ALTER TABLE popup_daily_stats ADD CONSTRAINT fk_popup_daily_stats_popup FOREIGN KEY (popup_id) REFERENCES popups (id);
DROP TABLE deleted_popups;

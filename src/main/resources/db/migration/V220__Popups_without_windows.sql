-- No popup opens as a browser window any more: browsers block a window nobody clicked for, so those opened as layers
-- anyway (user decision 2027-01-02). The statistics of deleted popups keep their rows under the same name.
UPDATE popups SET popup_type = 'LAYER' WHERE popup_type = 'WINDOW';
UPDATE deleted_popups SET popup_type = 'LAYER' WHERE popup_type = 'WINDOW';
ALTER TABLE popups DROP CONSTRAINT ck_popups_type;
ALTER TABLE popups ADD CONSTRAINT ck_popups_type CHECK (popup_type IN ('LAYER', 'TOP_BAR'));

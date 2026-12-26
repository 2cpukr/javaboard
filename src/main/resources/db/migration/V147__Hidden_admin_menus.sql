-- Admin menus super administrators leave out of the sidebar (메뉴 관리). Permissions and the pages stay as they are.
ALTER TABLE admin_menu_positions ADD COLUMN hidden BOOLEAN NOT NULL DEFAULT FALSE;

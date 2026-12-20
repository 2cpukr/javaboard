-- Member groups in an order the administrators choose (user decision 2026-12-20); existing groups keep their id order.
ALTER TABLE user_groups ADD COLUMN sort_order INT NOT NULL DEFAULT 0;
UPDATE user_groups SET sort_order = id;

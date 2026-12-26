-- A place on a kind of screen is one banner group's alone (BannerGroupAdminService), so groups have no order among
-- themselves any more. Groups already in one place together stay there until an administrator takes one off.
ALTER TABLE banner_groups DROP COLUMN sort_order;

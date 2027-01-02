-- A member's profile text (V60) may be written in the web editor: its document (JSON, checked by RichDocuments) stands beside
-- the plain text, which stays what its length, the member list's editing and older apps go by. NULL for one written as plain text.
ALTER TABLE member_bios ADD COLUMN content_doc TEXT;

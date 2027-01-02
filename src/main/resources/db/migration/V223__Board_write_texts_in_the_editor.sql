-- A board's write template and post notice (V45) may be written in the web editor: its document (JSON, checked by
-- RichDocuments) stands beside the plain text, which stays what plain text boards, the app's plain boxes and the check of
-- an untouched template go by. NULL for one written as plain text.
ALTER TABLE boards ADD COLUMN write_template_doc TEXT;
ALTER TABLE boards ADD COLUMN post_notice_doc TEXT;

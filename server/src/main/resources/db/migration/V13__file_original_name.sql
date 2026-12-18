ALTER TABLE stored_file ADD COLUMN original_name VARCHAR(255);

ALTER TABLE stored_file DROP CONSTRAINT stored_file_category_ck;

ALTER TABLE stored_file ADD CONSTRAINT stored_file_category_ck CHECK (category IN ('AVATAR', 'FINANCE_ATTACHMENT'));

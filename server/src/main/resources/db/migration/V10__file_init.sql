CREATE TABLE stored_file (
	id UUID NOT NULL,
	category VARCHAR(30) NOT NULL,
	owner_account_id UUID NOT NULL,
	content_type VARCHAR(100) NOT NULL,
	size_bytes BIGINT NOT NULL,
	object_key VARCHAR(200) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT stored_file_pk PRIMARY KEY (id),
	CONSTRAINT stored_file_category_ck CHECK (category IN ('AVATAR'))
);

ALTER TABLE stored_file DROP CONSTRAINT IF EXISTS stored_file_category_ck;
ALTER TABLE stored_file ADD CONSTRAINT stored_file_category_ck
	CHECK (category IN ('AVATAR', 'ASSET_INCIDENT_PHOTO', 'EVENT_COVER', 'TASK_ATTACHMENT', 'FINANCE_ATTACHMENT', 'DOCUMENT'));

CREATE TABLE club_document (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	title VARCHAR(150) NOT NULL,
	description VARCHAR(1000) NOT NULL DEFAULT '',
	owner_type VARCHAR(20) NOT NULL,
	owner_id UUID,
	owner_name VARCHAR(150) NOT NULL,
	term_id UUID,
	term_name VARCHAR(120),
	visibility VARCHAR(20) NOT NULL,
	created_by UUID NOT NULL,
	current_version INT NOT NULL DEFAULT 1,
	file_id UUID NOT NULL,
	file_name VARCHAR(255) NOT NULL,
	file_size BIGINT NOT NULL,
	content_type VARCHAR(120) NOT NULL,
	uploaded_by UUID NOT NULL,
	uploaded_by_name VARCHAR(120) NOT NULL,
	uploaded_at TIMESTAMP WITH TIME ZONE NOT NULL,
	hidden_by UUID,
	hidden_by_name VARCHAR(120),
	hidden_at TIMESTAMP WITH TIME ZONE,
	hidden_reason VARCHAR(500),
	search_text VARCHAR(600) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_document_pk PRIMARY KEY (id),
	CONSTRAINT club_document_owner_type_ck CHECK (owner_type IN ('CLUB', 'DEPARTMENT', 'EVENT')),
	CONSTRAINT club_document_visibility_ck CHECK (visibility IN ('CLUB', 'OWNER', 'BOARD')),
	CONSTRAINT club_document_current_version_ck CHECK (current_version >= 1)
);

CREATE INDEX club_document_club_uploaded_ix ON club_document (club_id, uploaded_at DESC);

CREATE TABLE club_document_tag (
	id UUID NOT NULL,
	document_id UUID NOT NULL,
	tag VARCHAR(30) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_document_tag_pk PRIMARY KEY (id),
	CONSTRAINT club_document_tag_doc_fk FOREIGN KEY (document_id) REFERENCES club_document (id),
	CONSTRAINT club_document_tag_uk UNIQUE (document_id, tag)
);

CREATE INDEX club_document_tag_doc_ix ON club_document_tag (document_id);

CREATE TABLE club_document_version (
	id UUID NOT NULL,
	document_id UUID NOT NULL,
	version_number INT NOT NULL,
	file_id UUID NOT NULL,
	file_name VARCHAR(255) NOT NULL,
	file_size BIGINT NOT NULL,
	content_type VARCHAR(120) NOT NULL,
	note VARCHAR(500) NOT NULL,
	uploaded_by UUID NOT NULL,
	uploaded_by_name VARCHAR(120) NOT NULL,
	uploaded_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_document_version_pk PRIMARY KEY (id),
	CONSTRAINT club_document_version_doc_fk FOREIGN KEY (document_id) REFERENCES club_document (id),
	CONSTRAINT club_document_version_uk UNIQUE (document_id, version_number),
	CONSTRAINT club_document_version_num_ck CHECK (version_number >= 1)
);

CREATE INDEX club_document_version_doc_ix ON club_document_version (document_id, version_number DESC);

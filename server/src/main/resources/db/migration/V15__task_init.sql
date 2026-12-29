CREATE TABLE club_task (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	club_name VARCHAR(150) NOT NULL,
	scope_type VARCHAR(20) NOT NULL,
	scope_id UUID,
	title VARCHAR(200) COLLATE "vi-x-icu" NOT NULL,
	description VARCHAR(5000) NOT NULL,
	assigner_id UUID NOT NULL,
	owner_id UUID NOT NULL,
	start_at TIMESTAMP WITH TIME ZONE NOT NULL,
	due_at TIMESTAMP WITH TIME ZONE NOT NULL,
	priority VARCHAR(20) NOT NULL,
	status VARCHAR(25) NOT NULL,
	submission_note VARCHAR(3000),
	submitted_at TIMESTAMP WITH TIME ZONE,
	review_comment VARCHAR(1000),
	cancel_reason VARCHAR(500),
	search_text TEXT NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_task_pk PRIMARY KEY (id),
	CONSTRAINT club_task_scope_ck CHECK (scope_type IN ('CLUB', 'EVENT', 'SUBCOMMITTEE')),
	CONSTRAINT club_task_priority_ck CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
	CONSTRAINT club_task_status_ck CHECK (status IN ('ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW', 'DONE', 'CANCELLED')),
	CONSTRAINT club_task_times_ck CHECK (due_at >= start_at)
);

CREATE INDEX club_task_club_due_ix ON club_task (club_id, due_at);
CREATE INDEX club_task_owner_due_ix ON club_task (owner_id, due_at);
CREATE INDEX club_task_scope_ix ON club_task (club_id, scope_type, scope_id);

CREATE TABLE task_collaborator (
	id UUID NOT NULL,
	task_id UUID NOT NULL,
	account_id UUID NOT NULL,
	active BOOLEAN NOT NULL DEFAULT TRUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT task_collaborator_pk PRIMARY KEY (id),
	CONSTRAINT task_collaborator_task_fk FOREIGN KEY (task_id) REFERENCES club_task (id),
	CONSTRAINT task_collaborator_uk UNIQUE (task_id, account_id)
);

CREATE INDEX task_collaborator_account_ix ON task_collaborator (account_id);

CREATE TABLE task_prerequisite (
	id UUID NOT NULL,
	task_id UUID NOT NULL,
	prerequisite_task_id UUID NOT NULL,
	active BOOLEAN NOT NULL DEFAULT TRUE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT task_prerequisite_pk PRIMARY KEY (id),
	CONSTRAINT task_prerequisite_task_fk FOREIGN KEY (task_id) REFERENCES club_task (id),
	CONSTRAINT task_prerequisite_prereq_fk FOREIGN KEY (prerequisite_task_id) REFERENCES club_task (id),
	CONSTRAINT task_prerequisite_uk UNIQUE (task_id, prerequisite_task_id),
	CONSTRAINT task_prerequisite_self_ck CHECK (task_id <> prerequisite_task_id)
);

CREATE TABLE task_history (
	id UUID NOT NULL,
	task_id UUID NOT NULL,
	actor_id UUID NOT NULL,
	from_status VARCHAR(25),
	to_status VARCHAR(25) NOT NULL,
	note VARCHAR(3000),
	at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT task_history_pk PRIMARY KEY (id),
	CONSTRAINT task_history_task_fk FOREIGN KEY (task_id) REFERENCES club_task (id)
);

CREATE INDEX task_history_task_at_ix ON task_history (task_id, at DESC);

CREATE TABLE task_change (
	id UUID NOT NULL,
	task_id UUID NOT NULL,
	actor_id UUID NOT NULL,
	field VARCHAR(30) NOT NULL,
	from_value TEXT NOT NULL,
	to_value TEXT NOT NULL,
	reason VARCHAR(500) NOT NULL,
	at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT task_change_pk PRIMARY KEY (id),
	CONSTRAINT task_change_task_fk FOREIGN KEY (task_id) REFERENCES club_task (id),
	CONSTRAINT task_change_field_ck CHECK (field IN ('OWNER', 'COLLABORATORS', 'START_AT', 'DUE_AT', 'PREREQUISITES'))
);

CREATE INDEX task_change_task_at_ix ON task_change (task_id, at DESC);

CREATE TABLE task_comment (
	id UUID NOT NULL,
	task_id UUID NOT NULL,
	author_id UUID NOT NULL,
	body VARCHAR(2000) NOT NULL,
	hidden_by UUID,
	hidden_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT task_comment_pk PRIMARY KEY (id),
	CONSTRAINT task_comment_task_fk FOREIGN KEY (task_id) REFERENCES club_task (id)
);

CREATE INDEX task_comment_task_created_ix ON task_comment (task_id, created_at ASC);

CREATE TABLE task_attachment (
	id UUID NOT NULL,
	task_id UUID NOT NULL,
	club_id UUID NOT NULL,
	file_id UUID NOT NULL,
	file_name VARCHAR(255) NOT NULL,
	content_type VARCHAR(100) NOT NULL,
	size_bytes BIGINT NOT NULL,
	uploaded_by UUID NOT NULL,
	kind VARCHAR(20) NOT NULL,
	comment_id UUID,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT task_attachment_pk PRIMARY KEY (id),
	CONSTRAINT task_attachment_task_fk FOREIGN KEY (task_id) REFERENCES club_task (id),
	CONSTRAINT task_attachment_comment_fk FOREIGN KEY (comment_id) REFERENCES task_comment (id),
	CONSTRAINT task_attachment_kind_ck CHECK (kind IN ('PENDING', 'SUBMISSION', 'COMMENT'))
);

CREATE INDEX task_attachment_task_ix ON task_attachment (task_id, kind);

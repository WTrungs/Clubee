CREATE TABLE notification (
	id UUID NOT NULL,
	club_id UUID,
	kind VARCHAR(10) NOT NULL,
	category VARCHAR(20) NOT NULL,
	title TEXT NOT NULL,
	body TEXT NOT NULL,
	sender_id UUID,
	target_type VARCHAR(20),
	target_club_id UUID,
	target_id VARCHAR(100),
	send_email BOOLEAN NOT NULL,
	audience_kind VARCHAR(20),
	audience_scope_id UUID,
	audience_label TEXT,
	pinned_at TIMESTAMP WITH TIME ZONE,
	pinned_by UUID,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT notification_pk PRIMARY KEY (id),
	CONSTRAINT notification_kind_ck CHECK (kind IN ('SYSTEM', 'MANUAL')),
	CONSTRAINT notification_manual_ck CHECK (kind = 'SYSTEM' OR (sender_id IS NOT NULL AND club_id IS NOT NULL))
);

CREATE INDEX notification_sender_ix ON notification (sender_id, kind, created_at DESC);

CREATE TABLE notification_recipient (
	id UUID NOT NULL,
	notification_id UUID NOT NULL,
	account_id UUID NOT NULL,
	read_at TIMESTAMP WITH TIME ZONE,
	email BOOLEAN NOT NULL,
	push BOOLEAN NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT notification_recipient_pk PRIMARY KEY (id),
	CONSTRAINT notification_recipient_notification_fk FOREIGN KEY (notification_id) REFERENCES notification (id),
	CONSTRAINT notification_recipient_ux UNIQUE (notification_id, account_id)
);

CREATE INDEX notification_recipient_account_ix ON notification_recipient (account_id, read_at);

CREATE TABLE notification_preference (
	id UUID NOT NULL,
	account_id UUID NOT NULL,
	channels JSON NOT NULL,
	revision BIGINT NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT notification_preference_pk PRIMARY KEY (id),
	CONSTRAINT notification_preference_account_ux UNIQUE (account_id)
);

CREATE TABLE mail_outbox (
	id UUID NOT NULL,
	recipient VARCHAR(254) NOT NULL,
	subject VARCHAR(200) NOT NULL,
	body TEXT,
	status VARCHAR(20) NOT NULL,
	attempts INTEGER NOT NULL,
	next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL,
	sent_at TIMESTAMP WITH TIME ZONE,
	last_error VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT mail_outbox_pk PRIMARY KEY (id),
	CONSTRAINT mail_outbox_status_ck CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
);

CREATE INDEX mail_outbox_due_ix ON mail_outbox (status, next_attempt_at);

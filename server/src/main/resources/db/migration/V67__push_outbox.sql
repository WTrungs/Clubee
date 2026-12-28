DELETE FROM notification_device_token;

ALTER TABLE notification_device_token
	ADD COLUMN session_primary_id CHAR(36) NOT NULL,
	ADD CONSTRAINT notification_device_token_session_fk
		FOREIGN KEY (session_primary_id) REFERENCES SPRING_SESSION (PRIMARY_ID) ON DELETE CASCADE;

CREATE INDEX notification_device_token_session_ix ON notification_device_token (session_primary_id);

CREATE TABLE push_outbox (
	id UUID NOT NULL,
	notification_id UUID NOT NULL,
	account_id UUID NOT NULL,
	device_token_id UUID NOT NULL,
	status VARCHAR(20) NOT NULL,
	attempts INTEGER NOT NULL,
	next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL,
	sent_at TIMESTAMP WITH TIME ZONE,
	last_error VARCHAR(100),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT push_outbox_pk PRIMARY KEY (id),
	CONSTRAINT push_outbox_notification_fk FOREIGN KEY (notification_id) REFERENCES notification (id),
	CONSTRAINT push_outbox_device_token_fk FOREIGN KEY (device_token_id)
		REFERENCES notification_device_token (id) ON DELETE CASCADE,
	CONSTRAINT push_outbox_status_ck CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED'))
);

CREATE INDEX push_outbox_due_ix ON push_outbox (status, next_attempt_at);
CREATE INDEX push_outbox_device_token_ix ON push_outbox (device_token_id);

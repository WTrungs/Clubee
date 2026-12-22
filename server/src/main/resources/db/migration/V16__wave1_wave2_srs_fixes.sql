DROP INDEX IF EXISTS event_staff_active_uk;
CREATE UNIQUE INDEX event_staff_active_uk
	ON event_staff (subcommittee_id, account_id)
	WHERE left_at IS NULL;
CREATE INDEX IF NOT EXISTS event_staff_event_account_ix
	ON event_staff (event_id, account_id)
	WHERE left_at IS NULL;

DROP INDEX IF EXISTS event_staff_signup_pending_uk;
CREATE UNIQUE INDEX event_staff_signup_pending_uk
	ON event_staff_signup_request (subcommittee_id, account_id)
	WHERE status = 'PENDING';

CREATE UNIQUE INDEX event_registration_guest_email_active_uk
	ON event_registration (event_id, lower(guest_email))
	WHERE guest_email IS NOT NULL AND status <> 'CANCELLED';

CREATE UNIQUE INDEX event_registration_guest_phone_active_uk
	ON event_registration (event_id, guest_phone)
	WHERE guest_phone IS NOT NULL AND status <> 'CANCELLED';

CREATE TABLE task_overdue_record (
	id UUID NOT NULL,
	task_id UUID NOT NULL,
	due_at TIMESTAMP WITH TIME ZONE NOT NULL,
	recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT task_overdue_record_pk PRIMARY KEY (id),
	CONSTRAINT task_overdue_record_task_fk FOREIGN KEY (task_id) REFERENCES club_task (id)
);

CREATE INDEX task_overdue_record_task_ix ON task_overdue_record (task_id, recorded_at DESC);
CREATE UNIQUE INDEX task_overdue_record_task_due_uk ON task_overdue_record (task_id, due_at);

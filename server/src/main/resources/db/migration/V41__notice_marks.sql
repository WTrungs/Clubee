ALTER TABLE club_task
	ADD COLUMN reminded_for TIMESTAMP WITH TIME ZONE,
	ADD COLUMN overdue_handled_for TIMESTAMP WITH TIME ZONE;

CREATE INDEX club_task_open_due_ix ON club_task (due_at)
	WHERE status IN ('ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW');

ALTER TABLE asset_loan
	ADD COLUMN overdue_notified_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX asset_loan_on_loan_due_ix ON asset_loan (due_on)
	WHERE status = 'ON_LOAN' AND overdue_notified_at IS NULL;

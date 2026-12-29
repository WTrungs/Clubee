ALTER TABLE contribution_record ADD COLUMN ref_day DATE;

CREATE UNIQUE INDEX contribution_record_attendance_ux
	ON contribution_record (ref_type, ref_id, account_id, ref_day) NULLS NOT DISTINCT
	WHERE source = 'ATTENDANCE';

CREATE UNIQUE INDEX contribution_record_task_ux
	ON contribution_record (ref_id)
	WHERE source = 'TASK';

CREATE UNIQUE INDEX contribution_record_event_role_ux
	ON contribution_record (ref_id, account_id)
	WHERE source = 'EVENT_ROLE';

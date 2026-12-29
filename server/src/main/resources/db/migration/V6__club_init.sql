CREATE TABLE club (
	id UUID NOT NULL,
	name VARCHAR(100) COLLATE "vi-x-icu" NOT NULL,
	short_name VARCHAR(10) NOT NULL,
	field VARCHAR(50) NOT NULL,
	description VARCHAR(1000) NOT NULL,
	founded_on DATE NOT NULL,
	contact_email VARCHAR(254),
	contact_phone VARCHAR(11),
	contact_url VARCHAR(200),
	rules VARCHAR(5000) NOT NULL,
	collects_student_id BOOLEAN NOT NULL,
	status VARCHAR(20) NOT NULL,
	search_name TEXT NOT NULL,
	search_directory TEXT NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_pk PRIMARY KEY (id),
	CONSTRAINT club_status_ck CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DISSOLVED'))
);

CREATE INDEX club_status_ix ON club (status);

CREATE TABLE club_settings (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	probation_step BOOLEAN NOT NULL,
	contribution_leaderboard_enabled BOOLEAN NOT NULL,
	invite_link_days INTEGER NOT NULL,
	registration_cancel_hours INTEGER NOT NULL,
	reschedule_confirm_hours INTEGER NOT NULL,
	attendance_lead_minutes INTEGER NOT NULL,
	attendance_qr_rotate_seconds INTEGER NOT NULL,
	attendance_edit_hours INTEGER NOT NULL,
	task_reminder_days INTEGER NOT NULL,
	task_overload_threshold INTEGER NOT NULL,
	expense_receipt_threshold INTEGER NOT NULL,
	advance_settle_days INTEGER NOT NULL,
	semester1_start VARCHAR(5) NOT NULL,
	semester2_start VARCHAR(5) NOT NULL,
	summer_start VARCHAR(5),
	updated_by UUID,
	changed_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_settings_pk PRIMARY KEY (id),
	CONSTRAINT club_settings_club_ux UNIQUE (club_id),
	CONSTRAINT club_settings_club_fk FOREIGN KEY (club_id) REFERENCES club (id),
	CONSTRAINT club_settings_invite_ck CHECK (invite_link_days BETWEEN 1 AND 30),
	CONSTRAINT club_settings_cancel_ck CHECK (registration_cancel_hours BETWEEN 0 AND 168),
	CONSTRAINT club_settings_reschedule_ck CHECK (reschedule_confirm_hours BETWEEN 1 AND 168),
	CONSTRAINT club_settings_lead_ck CHECK (attendance_lead_minutes BETWEEN 0 AND 120),
	CONSTRAINT club_settings_qr_ck CHECK (attendance_qr_rotate_seconds BETWEEN 10 AND 300),
	CONSTRAINT club_settings_edit_ck CHECK (attendance_edit_hours BETWEEN 1 AND 720),
	CONSTRAINT club_settings_reminder_ck CHECK (task_reminder_days BETWEEN 0 AND 14),
	CONSTRAINT club_settings_overload_ck CHECK (task_overload_threshold BETWEEN 1 AND 30),
	CONSTRAINT club_settings_receipt_ck CHECK (expense_receipt_threshold BETWEEN 0 AND 100000000),
	CONSTRAINT club_settings_advance_ck CHECK (advance_settle_days BETWEEN 1 AND 90)
);

CREATE TABLE club_status_change (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	from_status VARCHAR(20) NOT NULL,
	to_status VARCHAR(20) NOT NULL,
	reason VARCHAR(500) NOT NULL,
	changed_by UUID NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_status_change_pk PRIMARY KEY (id),
	CONSTRAINT club_status_change_club_fk FOREIGN KEY (club_id) REFERENCES club (id),
	CONSTRAINT club_status_change_from_ck CHECK (from_status IN ('ACTIVE', 'SUSPENDED', 'DISSOLVED')),
	CONSTRAINT club_status_change_to_ck CHECK (to_status IN ('ACTIVE', 'SUSPENDED', 'DISSOLVED'))
);

CREATE INDEX club_status_change_club_ix ON club_status_change (club_id, created_at);

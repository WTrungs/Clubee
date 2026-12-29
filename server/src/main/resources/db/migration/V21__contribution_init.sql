CREATE TABLE contribution_rule_set (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	sequence INTEGER NOT NULL,
	effective_from TIMESTAMP WITH TIME ZONE NOT NULL,
	created_by UUID NOT NULL,
	attendance_present SMALLINT NOT NULL,
	attendance_late SMALLINT NOT NULL,
	attendance_excused SMALLINT NOT NULL,
	attendance_absent SMALLINT NOT NULL,
	task_done SMALLINT NOT NULL,
	task_late_penalty SMALLINT NOT NULL,
	role_event_lead SMALLINT NOT NULL,
	role_subcommittee_lead SMALLINT NOT NULL,
	role_member SMALLINT NOT NULL,
	role_collaborator SMALLINT NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT contribution_rule_set_pk PRIMARY KEY (id),
	CONSTRAINT contribution_rule_set_sequence_ux UNIQUE (club_id, sequence),
	CONSTRAINT contribution_rule_set_sequence_ck CHECK (sequence > 0),
	CONSTRAINT contribution_rule_set_points_ck CHECK (
		attendance_present BETWEEN -100 AND 100
		AND attendance_late BETWEEN -100 AND 100
		AND attendance_excused BETWEEN -100 AND 100
		AND attendance_absent BETWEEN -100 AND 100
		AND task_done BETWEEN -100 AND 100
		AND task_late_penalty BETWEEN -100 AND 100
		AND role_event_lead BETWEEN -100 AND 100
		AND role_subcommittee_lead BETWEEN -100 AND 100
		AND role_member BETWEEN -100 AND 100
		AND role_collaborator BETWEEN -100 AND 100)
);

CREATE INDEX contribution_rule_set_effective_ix ON contribution_rule_set (club_id, effective_from);

CREATE TABLE contribution_record (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	source VARCHAR(20) NOT NULL,
	ref_type VARCHAR(10),
	ref_id UUID,
	ref_label VARCHAR(300) NOT NULL,
	detail VARCHAR(300) NOT NULL,
	points INTEGER NOT NULL,
	recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
	rule_set_id UUID,
	adjusted_by UUID,
	reason VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT contribution_record_pk PRIMARY KEY (id),
	CONSTRAINT contribution_record_rule_set_fk FOREIGN KEY (rule_set_id) REFERENCES contribution_rule_set (id),
	CONSTRAINT contribution_record_source_ck CHECK (
		source IN ('ATTENDANCE', 'ATTENDANCE_EDIT', 'TASK', 'EVENT_ROLE', 'MANUAL')),
	CONSTRAINT contribution_record_ref_type_ck CHECK (ref_type IS NULL OR ref_type IN ('SESSION', 'EVENT', 'TASK')),
	CONSTRAINT contribution_record_ref_ck CHECK ((ref_type IS NULL) = (ref_id IS NULL)),
	CONSTRAINT contribution_record_points_ck CHECK (points <> 0),
	CONSTRAINT contribution_record_manual_ck CHECK ((source = 'MANUAL') = (adjusted_by IS NOT NULL AND reason IS NOT NULL)),
	CONSTRAINT contribution_record_rule_ck CHECK ((source = 'MANUAL') = (rule_set_id IS NULL))
);

CREATE INDEX contribution_record_club_ix ON contribution_record (club_id, recorded_at);

CREATE INDEX contribution_record_account_ix ON contribution_record (club_id, account_id, recorded_at);

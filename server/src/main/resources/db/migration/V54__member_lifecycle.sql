CREATE TABLE leave_request (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	membership_id UUID NOT NULL,
	account_id UUID NOT NULL,
	reason VARCHAR(500) NOT NULL,
	status VARCHAR(20) NOT NULL,
	decided_by UUID,
	decided_at TIMESTAMP WITH TIME ZONE,
	decision_note VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT leave_request_pk PRIMARY KEY (id),
	CONSTRAINT leave_request_status_ck CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'CLOSED')),
	CONSTRAINT leave_request_decision_ck CHECK ((status = 'PENDING') = (decided_at IS NULL)
		AND (decided_at IS NULL) = (decided_by IS NULL))
);

CREATE UNIQUE INDEX leave_request_pending_ux ON leave_request (membership_id) WHERE status = 'PENDING';
CREATE INDEX leave_request_club_ix ON leave_request (club_id, status);

CREATE TABLE member_backlog_item (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	membership_id UUID NOT NULL,
	former_member_id UUID NOT NULL,
	kind VARCHAR(20) NOT NULL,
	ref_id UUID NOT NULL,
	resolution_action VARCHAR(20),
	resolution_person_id UUID,
	resolution_reason VARCHAR(500),
	resolved_by UUID,
	resolved_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT member_backlog_item_pk PRIMARY KEY (id),
	CONSTRAINT member_backlog_item_kind_ck CHECK (kind IN ('TASK', 'TASK_REVIEW', 'POSITION', 'ASSET_LOAN')),
	CONSTRAINT member_backlog_item_action_ck CHECK (resolution_action IS NULL
		OR resolution_action IN ('REASSIGN', 'APPOINT', 'DISMISS')),
	CONSTRAINT member_backlog_item_resolution_ck CHECK ((resolution_action IS NULL) = (resolved_by IS NULL)
		AND (resolution_action IS NULL) = (resolved_at IS NULL))
);

CREATE UNIQUE INDEX member_backlog_item_ref_ux ON member_backlog_item (membership_id, kind, ref_id);
CREATE INDEX member_backlog_item_club_ix ON member_backlog_item (club_id);

ALTER TABLE task_change DROP CONSTRAINT task_change_field_ck;
ALTER TABLE task_change ADD CONSTRAINT task_change_field_ck CHECK (
	field IN ('OWNER', 'ASSIGNER', 'COLLABORATORS', 'START_AT', 'DUE_AT', 'PREREQUISITES'));

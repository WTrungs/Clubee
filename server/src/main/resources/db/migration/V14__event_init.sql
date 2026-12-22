ALTER TABLE stored_file DROP CONSTRAINT stored_file_category_ck;
ALTER TABLE stored_file ADD CONSTRAINT stored_file_category_ck
	CHECK (category IN ('AVATAR', 'ASSET_INCIDENT_PHOTO', 'EVENT_COVER', 'TASK_ATTACHMENT'));

CREATE TABLE club_event (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	club_name VARCHAR(150) NOT NULL,
	name VARCHAR(150) COLLATE "vi-x-icu" NOT NULL,
	description VARCHAR(5000) NOT NULL,
	cover_file_id UUID,
	start_at TIMESTAMP WITH TIME ZONE NOT NULL,
	end_at TIMESTAMP WITH TIME ZONE NOT NULL,
	format VARCHAR(20) NOT NULL,
	location VARCHAR(200) NOT NULL,
	online_url VARCHAR(500),
	capacity INTEGER,
	registration_deadline TIMESTAMP WITH TIME ZONE,
	open_to_guests BOOLEAN NOT NULL DEFAULT FALSE,
	public_activity BOOLEAN NOT NULL DEFAULT FALSE,
	status VARCHAR(30) NOT NULL,
	proposer_id UUID NOT NULL,
	approver_id UUID,
	lead_account_id UUID,
	staff_signup_open BOOLEAN NOT NULL DEFAULT FALSE,
	rejection_reason VARCHAR(500),
	cancellation_reason VARCHAR(500),
	status_before_cancel VARCHAR(30),
	search_text TEXT NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_event_pk PRIMARY KEY (id),
	CONSTRAINT club_event_format_ck CHECK (format IN ('OFFLINE', 'ONLINE', 'HYBRID')),
	CONSTRAINT club_event_status_ck CHECK (status IN (
		'DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REGISTRATION_OPEN', 'ONGOING', 'ENDED', 'CLOSED', 'CANCELLED')),
	CONSTRAINT club_event_times_ck CHECK (end_at > start_at),
	CONSTRAINT club_event_capacity_ck CHECK (capacity IS NULL OR (capacity >= 1 AND capacity <= 99999))
);

CREATE INDEX club_event_club_start_ix ON club_event (club_id, start_at DESC);

CREATE TABLE event_schedule_change (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	old_start_at TIMESTAMP WITH TIME ZONE NOT NULL,
	old_end_at TIMESTAMP WITH TIME ZONE NOT NULL,
	new_start_at TIMESTAMP WITH TIME ZONE NOT NULL,
	new_end_at TIMESTAMP WITH TIME ZONE NOT NULL,
	reason VARCHAR(500) NOT NULL,
	actor_id UUID NOT NULL,
	actor_name VARCHAR(150) NOT NULL,
	changed_at TIMESTAMP WITH TIME ZONE NOT NULL,
	reconfirm_deadline TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_schedule_change_pk PRIMARY KEY (id),
	CONSTRAINT event_schedule_change_event_fk FOREIGN KEY (event_id) REFERENCES club_event (id)
);

CREATE INDEX event_schedule_change_event_ix ON event_schedule_change (event_id, changed_at DESC);

CREATE TABLE event_subcommittee (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	club_id UUID NOT NULL,
	name VARCHAR(120) COLLATE "vi-x-icu" NOT NULL,
	description VARCHAR(1000) NOT NULL,
	quota INTEGER,
	lead_account_id UUID,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_subcommittee_pk PRIMARY KEY (id),
	CONSTRAINT event_subcommittee_event_fk FOREIGN KEY (event_id) REFERENCES club_event (id),
	CONSTRAINT event_subcommittee_quota_ck CHECK (quota IS NULL OR (quota >= 1 AND quota <= 9999))
);

CREATE INDEX event_subcommittee_event_ix ON event_subcommittee (event_id);

CREATE TABLE event_staff (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	subcommittee_id UUID NOT NULL,
	account_id UUID NOT NULL,
	kind VARCHAR(20) NOT NULL,
	over_quota BOOLEAN NOT NULL DEFAULT FALSE,
	joined_at TIMESTAMP WITH TIME ZONE NOT NULL,
	left_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_staff_pk PRIMARY KEY (id),
	CONSTRAINT event_staff_event_fk FOREIGN KEY (event_id) REFERENCES club_event (id),
	CONSTRAINT event_staff_subcommittee_fk FOREIGN KEY (subcommittee_id) REFERENCES event_subcommittee (id),
	CONSTRAINT event_staff_kind_ck CHECK (kind IN ('MEMBER', 'COLLABORATOR'))
);

CREATE UNIQUE INDEX event_staff_active_uk
	ON event_staff (event_id, account_id)
	WHERE left_at IS NULL;
CREATE INDEX event_staff_subcommittee_ix ON event_staff (subcommittee_id);

CREATE TABLE event_staff_signup_request (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	subcommittee_id UUID NOT NULL,
	account_id UUID NOT NULL,
	note VARCHAR(500) NOT NULL,
	status VARCHAR(20) NOT NULL,
	decided_by UUID,
	decided_at TIMESTAMP WITH TIME ZONE,
	reason VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_staff_signup_request_pk PRIMARY KEY (id),
	CONSTRAINT event_staff_signup_request_event_fk FOREIGN KEY (event_id) REFERENCES club_event (id),
	CONSTRAINT event_staff_signup_request_subcommittee_fk FOREIGN KEY (subcommittee_id) REFERENCES event_subcommittee (id),
	CONSTRAINT event_staff_signup_request_status_ck CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE UNIQUE INDEX event_staff_signup_pending_uk
	ON event_staff_signup_request (event_id, account_id)
	WHERE status = 'PENDING';

CREATE TABLE event_registration (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID,
	guest_full_name VARCHAR(100),
	guest_email VARCHAR(254),
	guest_phone VARCHAR(20),
	guest_code VARCHAR(40),
	status VARCHAR(25) NOT NULL,
	registered_at TIMESTAMP WITH TIME ZONE NOT NULL,
	promoted_at TIMESTAMP WITH TIME ZONE,
	reconfirm_deadline TIMESTAMP WITH TIME ZONE,
	cancelled_at TIMESTAMP WITH TIME ZONE,
	cancel_kind VARCHAR(20),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_registration_pk PRIMARY KEY (id),
	CONSTRAINT event_registration_event_fk FOREIGN KEY (event_id) REFERENCES club_event (id),
	CONSTRAINT event_registration_status_ck CHECK (status IN ('CONFIRMED', 'WAITLISTED', 'RECONFIRM_PENDING', 'CANCELLED')),
	CONSTRAINT event_registration_cancel_kind_ck CHECK (cancel_kind IS NULL OR cancel_kind IN ('SELF', 'RECONFIRM_EXPIRED', 'EVENT_CANCELLED'))
);

CREATE UNIQUE INDEX event_registration_member_active_uk
	ON event_registration (event_id, account_id)
	WHERE account_id IS NOT NULL AND status <> 'CANCELLED';
CREATE UNIQUE INDEX event_registration_guest_code_uk
	ON event_registration (guest_code)
	WHERE guest_code IS NOT NULL;
CREATE INDEX event_registration_event_status_ix ON event_registration (event_id, status, registered_at);

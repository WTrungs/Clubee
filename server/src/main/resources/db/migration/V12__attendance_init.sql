CREATE TABLE club_session (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	scope_type VARCHAR(20) NOT NULL,
	department_id UUID,
	series_id UUID,
	title VARCHAR(150) COLLATE "vi-x-icu" NOT NULL,
	description VARCHAR(3000) NOT NULL,
	start_at TIMESTAMP WITH TIME ZONE NOT NULL,
	end_at TIMESTAMP WITH TIME ZONE NOT NULL,
	location VARCHAR(200) NOT NULL,
	capacity INTEGER,
	registration_deadline TIMESTAMP WITH TIME ZONE,
	search_text TEXT NOT NULL,
	attendance_closed_at TIMESTAMP WITH TIME ZONE,
	cancelled_at TIMESTAMP WITH TIME ZONE,
	cancelled_by UUID,
	cancel_reason VARCHAR(500),
	created_by UUID NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_session_pk PRIMARY KEY (id),
	CONSTRAINT club_session_scope_ck CHECK (scope_type IN ('CLUB', 'DEPARTMENT')),
	CONSTRAINT club_session_times_ck CHECK (end_at > start_at),
	CONSTRAINT club_session_capacity_ck CHECK (capacity IS NULL OR (capacity >= 1 AND capacity <= 99999))
);

CREATE INDEX club_session_club_start_ix ON club_session (club_id, start_at);
CREATE INDEX club_session_series_start_ix ON club_session (series_id, start_at);

CREATE TABLE session_registration (
	id UUID NOT NULL,
	session_id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	status VARCHAR(20) NOT NULL,
	registered_at TIMESTAMP WITH TIME ZONE NOT NULL,
	promoted_at TIMESTAMP WITH TIME ZONE,
	cancelled_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT session_registration_pk PRIMARY KEY (id),
	CONSTRAINT session_registration_session_fk FOREIGN KEY (session_id) REFERENCES club_session (id),
	CONSTRAINT session_registration_status_ck CHECK (status IN ('CONFIRMED', 'WAITLISTED', 'CANCELLED'))
);

CREATE UNIQUE INDEX session_registration_active_uk
	ON session_registration (session_id, account_id)
	WHERE status <> 'CANCELLED';
CREATE INDEX session_registration_queue_ix ON session_registration (session_id, status, registered_at);

CREATE TABLE absence_request (
	id UUID NOT NULL,
	session_id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	reason VARCHAR(500) NOT NULL,
	status VARCHAR(20) NOT NULL,
	decided_by UUID,
	decided_at TIMESTAMP WITH TIME ZONE,
	decision_note VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT absence_request_pk PRIMARY KEY (id),
	CONSTRAINT absence_request_session_fk FOREIGN KEY (session_id) REFERENCES club_session (id),
	CONSTRAINT absence_request_status_ck CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN'))
);

CREATE UNIQUE INDEX absence_request_active_uk
	ON absence_request (session_id, account_id)
	WHERE status IN ('PENDING', 'APPROVED');
CREATE INDEX absence_request_session_created_ix ON absence_request (session_id, created_at DESC);

CREATE TABLE session_attendance_record (
	id UUID NOT NULL,
	session_id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	status VARCHAR(20) NOT NULL,
	method VARCHAR(20) NOT NULL,
	recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
	recorded_by UUID NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT session_attendance_record_pk PRIMARY KEY (id),
	CONSTRAINT session_attendance_record_session_fk FOREIGN KEY (session_id) REFERENCES club_session (id),
	CONSTRAINT session_attendance_record_unique UNIQUE (session_id, account_id),
	CONSTRAINT session_attendance_record_status_ck CHECK (status IN ('PRESENT', 'LATE', 'EXCUSED', 'ABSENT')),
	CONSTRAINT session_attendance_record_method_ck CHECK (method IN ('MANUAL', 'QR'))
);

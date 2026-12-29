CREATE TABLE event_attendance_day (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	club_id UUID NOT NULL,
	day_date DATE NOT NULL,
	closed_at TIMESTAMP WITH TIME ZONE,
	closed_by UUID,
	sheet_version BIGINT NOT NULL DEFAULT 0,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_attendance_day_pk PRIMARY KEY (id),
	CONSTRAINT event_attendance_day_uk UNIQUE (event_id, day_date)
);

CREATE TABLE event_attendance_record (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	club_id UUID NOT NULL,
	day_date DATE NOT NULL,
	account_id UUID NOT NULL,
	status VARCHAR(20) NOT NULL,
	method VARCHAR(20) NOT NULL,
	extra BOOLEAN NOT NULL DEFAULT FALSE,
	recorded_by UUID,
	recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_attendance_record_pk PRIMARY KEY (id),
	CONSTRAINT event_attendance_record_uk UNIQUE (event_id, day_date, account_id),
	CONSTRAINT event_attendance_record_status_ck CHECK (status IN ('PRESENT', 'LATE', 'EXCUSED', 'ABSENT')),
	CONSTRAINT event_attendance_record_method_ck CHECK (method IN ('MANUAL', 'QR'))
);

CREATE INDEX event_attendance_record_event_day_ix ON event_attendance_record (event_id, day_date);

CREATE TABLE event_attendance_change (
	id UUID NOT NULL,
	record_id UUID NOT NULL,
	from_status VARCHAR(20),
	to_status VARCHAR(20) NOT NULL,
	reason VARCHAR(500) NOT NULL,
	changed_by UUID NOT NULL,
	changed_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_attendance_change_pk PRIMARY KEY (id),
	CONSTRAINT event_attendance_change_record_fk FOREIGN KEY (record_id) REFERENCES event_attendance_record (id),
	CONSTRAINT event_attendance_change_from_ck CHECK (from_status IS NULL OR from_status IN ('PRESENT', 'LATE', 'EXCUSED', 'ABSENT')),
	CONSTRAINT event_attendance_change_to_ck CHECK (to_status IN ('PRESENT', 'LATE', 'EXCUSED', 'ABSENT'))
);

CREATE INDEX event_attendance_change_record_ix ON event_attendance_change (record_id, changed_at DESC);

CREATE TABLE event_guest_checkin (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	club_id UUID NOT NULL,
	day_date DATE NOT NULL,
	registration_id UUID NOT NULL,
	checked_in_by UUID NOT NULL,
	checked_in_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_guest_checkin_pk PRIMARY KEY (id),
	CONSTRAINT event_guest_checkin_uk UNIQUE (event_id, day_date, registration_id)
);

CREATE INDEX event_guest_checkin_event_day_ix ON event_guest_checkin (event_id, day_date);

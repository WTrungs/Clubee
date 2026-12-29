ALTER TABLE stored_file DROP CONSTRAINT stored_file_category_ck;
ALTER TABLE stored_file ADD CONSTRAINT stored_file_category_ck
	CHECK (category IN ('AVATAR', 'ASSET_INCIDENT_PHOTO'));

CREATE TABLE asset_incident_photo (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	file_id UUID NOT NULL,
	incident_id UUID,
	file_name VARCHAR(255) NOT NULL,
	uploaded_by UUID NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT asset_incident_photo_pk PRIMARY KEY (id),
	CONSTRAINT asset_incident_photo_incident_fk FOREIGN KEY (incident_id) REFERENCES asset_incident (id)
);

CREATE INDEX asset_incident_photo_incident_ix ON asset_incident_photo (incident_id);
CREATE INDEX asset_incident_photo_club_uploader_ix ON asset_incident_photo (club_id, uploaded_by);

ALTER TABLE club_session
	ADD COLUMN attendance_closed_by UUID,
	ADD COLUMN attendance_sheet_version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE session_attendance_record
	ADD COLUMN extra BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE session_attendance_change (
	id UUID NOT NULL,
	record_id UUID NOT NULL,
	changed_by UUID NOT NULL,
	changed_at TIMESTAMP WITH TIME ZONE NOT NULL,
	from_status VARCHAR(20),
	to_status VARCHAR(20) NOT NULL,
	reason VARCHAR(500) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT session_attendance_change_pk PRIMARY KEY (id),
	CONSTRAINT session_attendance_change_record_fk FOREIGN KEY (record_id) REFERENCES session_attendance_record (id),
	CONSTRAINT session_attendance_change_from_ck CHECK (from_status IS NULL OR from_status IN ('PRESENT', 'LATE', 'EXCUSED', 'ABSENT')),
	CONSTRAINT session_attendance_change_to_ck CHECK (to_status IN ('PRESENT', 'LATE', 'EXCUSED', 'ABSENT'))
);

CREATE INDEX session_attendance_change_record_ix ON session_attendance_change (record_id, changed_at ASC);

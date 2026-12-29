ALTER TABLE membership
	ADD COLUMN introduction VARCHAR(500),
	ADD COLUMN requested_at TIMESTAMP WITH TIME ZONE,
	ADD COLUMN display_title VARCHAR(60),
	ADD COLUMN internal_note VARCHAR(1000),
	ADD COLUMN exit_kind VARCHAR(20),
	ADD COLUMN leave_reason VARCHAR(500);

UPDATE membership SET requested_at = created_at;
UPDATE membership SET exit_kind = 'REJECTED' WHERE status = 'LEFT' AND joined_on IS NULL;

ALTER TABLE membership
	ALTER COLUMN requested_at SET NOT NULL,
	ADD CONSTRAINT membership_exit_kind_ck CHECK (exit_kind IS NULL
		OR (status = 'LEFT' AND exit_kind IN ('REJECTED', 'REMOVED', 'RESIGNED')));

CREATE INDEX membership_club_status_ix ON membership (club_id, status);

CREATE TABLE membership_status_change (
	id UUID NOT NULL,
	membership_id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	person_name VARCHAR(100) NOT NULL,
	actor_id UUID NOT NULL,
	actor_name VARCHAR(100) NOT NULL,
	from_status VARCHAR(20),
	to_status VARCHAR(20) NOT NULL,
	reason VARCHAR(500),
	occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT membership_status_change_pk PRIMARY KEY (id),
	CONSTRAINT membership_status_change_membership_fk FOREIGN KEY (membership_id) REFERENCES membership (id),
	CONSTRAINT membership_status_change_from_ck CHECK (from_status IS NULL
		OR from_status IN ('PENDING', 'PROBATION', 'ACTIVE', 'ON_LEAVE', 'LEFT')),
	CONSTRAINT membership_status_change_to_ck CHECK (to_status IN ('PENDING', 'PROBATION', 'ACTIVE', 'ON_LEAVE', 'LEFT'))
);

CREATE INDEX membership_status_change_membership_ix ON membership_status_change (membership_id, occurred_at DESC);
CREATE INDEX membership_status_change_club_ix ON membership_status_change (club_id, occurred_at DESC);

CREATE TABLE membership_info_change (
	id UUID NOT NULL,
	membership_id UUID NOT NULL,
	actor_id UUID NOT NULL,
	actor_name VARCHAR(100) NOT NULL,
	field VARCHAR(20) NOT NULL,
	from_value VARCHAR(1000),
	to_value VARCHAR(1000),
	occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT membership_info_change_pk PRIMARY KEY (id),
	CONSTRAINT membership_info_change_membership_fk FOREIGN KEY (membership_id) REFERENCES membership (id),
	CONSTRAINT membership_info_change_field_ck CHECK (field IN ('DISPLAY_TITLE', 'INTERNAL_NOTE', 'JOINED_ON'))
);

CREATE INDEX membership_info_change_membership_ix ON membership_info_change (membership_id, occurred_at DESC);

CREATE TABLE membership_department_stint (
	id UUID NOT NULL,
	membership_id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	person_name VARCHAR(100) NOT NULL,
	department_id UUID NOT NULL,
	department_name VARCHAR(80) NOT NULL,
	from_on DATE NOT NULL,
	to_on DATE,
	changed_by UUID,
	changed_by_name VARCHAR(100),
	opened_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT membership_department_stint_pk PRIMARY KEY (id),
	CONSTRAINT membership_department_stint_membership_fk FOREIGN KEY (membership_id) REFERENCES membership (id),
	CONSTRAINT membership_department_stint_days_ck CHECK (to_on IS NULL OR to_on >= from_on - 1)
);

CREATE UNIQUE INDEX membership_department_stint_open_ux ON membership_department_stint (membership_id)
	WHERE to_on IS NULL;
CREATE INDEX membership_department_stint_club_ix ON membership_department_stint (club_id, opened_at DESC);

INSERT INTO membership_department_stint (id, membership_id, club_id, account_id, person_name, department_id,
	department_name, from_on, to_on, opened_at, created_at, updated_at, version)
SELECT gen_random_uuid(), m.id, m.club_id, m.account_id, COALESCE(a.full_name, 'Người dùng không còn tồn tại'),
	m.main_department_id, COALESCE(d.name, 'Ban không còn tồn tại'), first_day.value,
	CASE WHEN m.left_on IS NULL THEN NULL ELSE GREATEST(m.left_on, first_day.value) END,
	m.created_at, now(), now(), 0
FROM membership m
CROSS JOIN LATERAL (
	SELECT COALESCE(m.joined_on, (m.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date) AS value
) first_day
LEFT JOIN account a ON a.id = m.account_id
LEFT JOIN org_department d ON d.id = m.main_department_id AND d.club_id = m.club_id
WHERE m.main_department_id IS NOT NULL;

CREATE TABLE membership (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	status VARCHAR(20) NOT NULL,
	joined_on DATE,
	left_on DATE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT membership_pk PRIMARY KEY (id),
	CONSTRAINT membership_status_ck CHECK (status IN ('PENDING', 'PROBATION', 'ACTIVE', 'ON_LEAVE', 'LEFT')),
	CONSTRAINT membership_left_on_ck CHECK ((status = 'LEFT') = (left_on IS NOT NULL))
);

CREATE UNIQUE INDEX membership_current_ux ON membership (club_id, account_id) WHERE status <> 'LEFT';

CREATE INDEX membership_account_ix ON membership (account_id);

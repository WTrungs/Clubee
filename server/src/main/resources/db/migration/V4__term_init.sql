CREATE TABLE term (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	name VARCHAR(100) NOT NULL,
	start_on DATE NOT NULL,
	end_on DATE NOT NULL,
	status VARCHAR(20) NOT NULL,
	created_by UUID NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT term_pk PRIMARY KEY (id),
	CONSTRAINT term_status_ck CHECK (status IN ('PREPARING', 'RUNNING', 'HANDING_OVER', 'CLOSED')),
	CONSTRAINT term_dates_ck CHECK (end_on > start_on)
);

CREATE UNIQUE INDEX term_current_ux ON term (club_id) WHERE status IN ('RUNNING', 'HANDING_OVER');

CREATE INDEX term_club_ix ON term (club_id);

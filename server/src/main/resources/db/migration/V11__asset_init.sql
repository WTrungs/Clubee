CREATE TABLE asset (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	name VARCHAR(120) COLLATE "vi-x-icu" NOT NULL,
	category VARCHAR(30) NOT NULL,
	unit_value BIGINT,
	location VARCHAR(120) NOT NULL,
	custodian_id UUID,
	note VARCHAR(500) NOT NULL,
	good_qty INTEGER NOT NULL,
	damaged_qty INTEGER NOT NULL,
	lost_qty INTEGER NOT NULL,
	disposed_qty INTEGER NOT NULL,
	search_text TEXT NOT NULL,
	created_by UUID NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT asset_pk PRIMARY KEY (id),
	CONSTRAINT asset_category_ck CHECK (category IN (
		'INSTRUMENT', 'AUDIO_LIGHTING', 'ELECTRONICS', 'FURNITURE',
		'COSTUME', 'SPORTS', 'STATIONERY', 'OTHER'
	)),
	CONSTRAINT asset_unit_value_ck CHECK (unit_value IS NULL OR (unit_value >= 0 AND unit_value <= 1000000000)),
	CONSTRAINT asset_good_qty_ck CHECK (good_qty >= 0 AND good_qty <= 9999),
	CONSTRAINT asset_damaged_qty_ck CHECK (damaged_qty >= 0 AND damaged_qty <= 9999),
	CONSTRAINT asset_lost_qty_ck CHECK (lost_qty >= 0 AND lost_qty <= 9999),
	CONSTRAINT asset_disposed_qty_ck CHECK (disposed_qty >= 0 AND disposed_qty <= 9999),
	CONSTRAINT asset_total_qty_ck CHECK (good_qty + damaged_qty + lost_qty + disposed_qty > 0)
);

CREATE INDEX asset_club_name_ix ON asset (club_id, name);
CREATE INDEX asset_club_category_ix ON asset (club_id, category);

CREATE TABLE asset_history (
	id UUID NOT NULL,
	asset_id UUID NOT NULL,
	club_id UUID NOT NULL,
	actor_id UUID NOT NULL,
	actor_name VARCHAR(100) NOT NULL,
	kind VARCHAR(20) NOT NULL,
	summary VARCHAR(500) NOT NULL,
	note VARCHAR(500),
	occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT asset_history_pk PRIMARY KEY (id),
	CONSTRAINT asset_history_asset_fk FOREIGN KEY (asset_id) REFERENCES asset (id),
	CONSTRAINT asset_history_kind_ck CHECK (kind IN (
		'CREATED', 'EDITED', 'CONDITION', 'CUSTODIAN', 'LOAN_OUT', 'RETURN', 'INCIDENT'
	))
);

CREATE INDEX asset_history_asset_occurred_ix ON asset_history (asset_id, occurred_at DESC);

CREATE TABLE asset_loan (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	asset_id UUID NOT NULL,
	asset_name VARCHAR(120) NOT NULL,
	borrower_id UUID NOT NULL,
	borrower_name VARCHAR(100) NOT NULL,
	quantity INTEGER NOT NULL,
	purpose VARCHAR(500) NOT NULL,
	borrow_on DATE NOT NULL,
	due_on DATE NOT NULL,
	status VARCHAR(20) NOT NULL,
	requested_at TIMESTAMP WITH TIME ZONE NOT NULL,
	decided_by UUID,
	decided_at TIMESTAMP WITH TIME ZONE,
	reject_reason VARCHAR(500),
	returned_at TIMESTAMP WITH TIME ZONE,
	returned_by UUID,
	returned_good INTEGER,
	returned_damaged INTEGER,
	returned_lost INTEGER,
	return_note VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT asset_loan_pk PRIMARY KEY (id),
	CONSTRAINT asset_loan_asset_fk FOREIGN KEY (asset_id) REFERENCES asset (id),
	CONSTRAINT asset_loan_quantity_ck CHECK (quantity >= 1 AND quantity <= 9999),
	CONSTRAINT asset_loan_dates_ck CHECK (due_on >= borrow_on),
	CONSTRAINT asset_loan_status_ck CHECK (status IN ('PENDING', 'ON_LOAN', 'RETURNED', 'REJECTED'))
);

CREATE INDEX asset_loan_club_status_ix ON asset_loan (club_id, status);
CREATE INDEX asset_loan_asset_status_ix ON asset_loan (asset_id, status);
CREATE INDEX asset_loan_club_borrower_ix ON asset_loan (club_id, borrower_id);

CREATE TABLE asset_incident (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	asset_id UUID NOT NULL,
	asset_name VARCHAR(120) NOT NULL,
	loan_id UUID,
	borrower_id UUID,
	borrower_name VARCHAR(100),
	kind VARCHAR(20) NOT NULL,
	quantity INTEGER NOT NULL,
	description VARCHAR(500) NOT NULL,
	resolution VARCHAR(20) NOT NULL,
	resolution_note VARCHAR(500),
	reported_by UUID NOT NULL,
	reported_by_name VARCHAR(100) NOT NULL,
	reported_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT asset_incident_pk PRIMARY KEY (id),
	CONSTRAINT asset_incident_asset_fk FOREIGN KEY (asset_id) REFERENCES asset (id),
	CONSTRAINT asset_incident_loan_fk FOREIGN KEY (loan_id) REFERENCES asset_loan (id),
	CONSTRAINT asset_incident_kind_ck CHECK (kind IN ('DAMAGED', 'LOST')),
	CONSTRAINT asset_incident_quantity_ck CHECK (quantity >= 1 AND quantity <= 9999),
	CONSTRAINT asset_incident_resolution_ck CHECK (resolution IN ('REPAIR', 'COMPENSATE', 'DISPOSE', 'RECORD'))
);

CREATE INDEX asset_incident_club_reported_ix ON asset_incident (club_id, reported_at DESC);
CREATE INDEX asset_incident_asset_reported_ix ON asset_incident (asset_id, reported_at DESC);

CREATE TABLE fund (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	kind VARCHAR(20) NOT NULL,
	event_id UUID,
	status VARCHAR(20) NOT NULL,
	settled_at TIMESTAMP WITH TIME ZONE,
	settled_by UUID,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT fund_pk PRIMARY KEY (id),
	CONSTRAINT fund_kind_ck CHECK (kind IN ('GENERAL', 'EVENT')),
	CONSTRAINT fund_status_ck CHECK (status IN ('OPEN', 'SETTLED')),
	CONSTRAINT fund_event_ck CHECK ((kind = 'GENERAL' AND event_id IS NULL) OR (kind = 'EVENT' AND event_id IS NOT NULL))
);

CREATE UNIQUE INDEX fund_general_ux ON fund (club_id) WHERE kind = 'GENERAL';

CREATE UNIQUE INDEX fund_event_ux ON fund (event_id) WHERE event_id IS NOT NULL;

CREATE TABLE fin_transaction (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	fund_id UUID NOT NULL,
	type VARCHAR(20) NOT NULL,
	direction VARCHAR(10) NOT NULL,
	target_fund_id UUID,
	amount BIGINT NOT NULL,
	category VARCHAR(30) NOT NULL,
	description VARCHAR(200) NOT NULL,
	search_text VARCHAR(400) NOT NULL,
	occurred_on DATE,
	status VARCHAR(20) NOT NULL,
	proposer_id UUID NOT NULL,
	approver_id UUID,
	poster_id UUID,
	original_id UUID,
	supplement_of_id UUID,
	advance_id UUID,
	approved_amount BIGINT,
	actual_amount BIGINT,
	post_note VARCHAR(500),
	rejection_reason VARCHAR(500),
	decided_at TIMESTAMP WITH TIME ZONE,
	posted_at TIMESTAMP WITH TIME ZONE,
	cancelled_by UUID,
	cancelled_at TIMESTAMP WITH TIME ZONE,
	cancellation_reason VARCHAR(500),
	sort_date DATE NOT NULL,
	sort_at TIMESTAMP WITH TIME ZONE NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT fin_transaction_pk PRIMARY KEY (id),
	CONSTRAINT fin_transaction_fund_fk FOREIGN KEY (fund_id) REFERENCES fund (id),
	CONSTRAINT fin_transaction_target_fk FOREIGN KEY (target_fund_id) REFERENCES fund (id),
	CONSTRAINT fin_transaction_original_fk FOREIGN KEY (original_id) REFERENCES fin_transaction (id),
	CONSTRAINT fin_transaction_supplement_fk FOREIGN KEY (supplement_of_id) REFERENCES fin_transaction (id),
	CONSTRAINT fin_transaction_amount_ck CHECK (amount > 0),
	CONSTRAINT fin_transaction_approved_amount_ck CHECK (approved_amount IS NULL OR approved_amount > 0),
	CONSTRAINT fin_transaction_actual_amount_ck CHECK (actual_amount IS NULL OR actual_amount > 0),
	CONSTRAINT fin_transaction_type_ck CHECK (type IN ('INCOME', 'EXPENSE', 'ADJUSTMENT', 'TRANSFER')),
	CONSTRAINT fin_transaction_direction_ck CHECK (direction IN ('IN', 'OUT')),
	CONSTRAINT fin_transaction_status_ck CHECK (status IN ('PROPOSED', 'APPROVED', 'POSTED', 'REJECTED', 'WITHDRAWN',
		'CANCELLED')),
	CONSTRAINT fin_transaction_category_ck CHECK (category IN ('MEMBER_DUES', 'SPONSORSHIP', 'EVENT_REVENUE',
		'OTHER_INCOME', 'EQUIPMENT', 'VENUE', 'PRINTING', 'FOOD', 'TRAVEL', 'OTHER_EXPENSE', 'REFUND', 'FUND_TRANSFER',
		'CO_HOST_SHARE')),
	CONSTRAINT fin_transaction_posted_ck CHECK (status <> 'POSTED' OR (occurred_on IS NOT NULL AND posted_at IS NOT NULL))
);

CREATE INDEX fin_transaction_fund_status_ix ON fin_transaction (fund_id, status);

CREATE INDEX fin_transaction_target_ix ON fin_transaction (target_fund_id) WHERE target_fund_id IS NOT NULL;

CREATE INDEX fin_transaction_club_order_ix ON fin_transaction (club_id, sort_date DESC, sort_at DESC);

CREATE INDEX fin_transaction_original_ix ON fin_transaction (original_id) WHERE original_id IS NOT NULL;

CREATE INDEX fin_transaction_supplement_ix ON fin_transaction (supplement_of_id) WHERE supplement_of_id IS NOT NULL;

CREATE TABLE fin_attachment (
	id UUID NOT NULL,
	file_id UUID NOT NULL,
	club_id UUID NOT NULL,
	uploaded_by UUID NOT NULL,
	purpose VARCHAR(20),
	transaction_id UUID,
	advance_line_id UUID,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT fin_attachment_pk PRIMARY KEY (id),
	CONSTRAINT fin_attachment_file_uk UNIQUE (file_id),
	CONSTRAINT fin_attachment_transaction_fk FOREIGN KEY (transaction_id) REFERENCES fin_transaction (id),
	CONSTRAINT fin_attachment_purpose_ck CHECK (purpose IN ('CREATION', 'RECEIPT', 'SETTLEMENT')),
	CONSTRAINT fin_attachment_owner_ck CHECK (purpose IS NULL OR transaction_id IS NOT NULL OR advance_line_id IS NOT NULL)
);

CREATE INDEX fin_attachment_transaction_ix ON fin_attachment (transaction_id) WHERE transaction_id IS NOT NULL;

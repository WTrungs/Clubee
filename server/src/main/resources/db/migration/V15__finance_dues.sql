CREATE TABLE dues_campaign (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	name VARCHAR(100) NOT NULL,
	amount BIGINT NOT NULL,
	due_on DATE NOT NULL,
	status VARCHAR(10) NOT NULL,
	opened_by UUID NOT NULL,
	opened_at TIMESTAMP WITH TIME ZONE NOT NULL,
	closed_by UUID,
	closed_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT dues_campaign_pk PRIMARY KEY (id),
	CONSTRAINT dues_campaign_amount_ck CHECK (amount > 0 AND amount <= 1000000000),
	CONSTRAINT dues_campaign_status_ck CHECK (status IN ('OPEN', 'CLOSED')),
	CONSTRAINT dues_campaign_closed_ck CHECK ((status = 'OPEN' AND closed_at IS NULL AND closed_by IS NULL)
		OR (status = 'CLOSED' AND closed_at IS NOT NULL AND closed_by IS NOT NULL))
);

CREATE INDEX dues_campaign_club_ix ON dues_campaign (club_id, opened_at);

CREATE TABLE dues_item (
	id UUID NOT NULL,
	campaign_id UUID NOT NULL,
	club_id UUID NOT NULL,
	membership_id UUID NOT NULL,
	account_id UUID NOT NULL,
	member_name VARCHAR(100) NOT NULL,
	department_name VARCHAR(100),
	amount_due BIGINT NOT NULL,
	paid_amount BIGINT NOT NULL,
	exemption_kind VARCHAR(10),
	exemption_reason VARCHAR(500),
	exemption_by UUID,
	exemption_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT dues_item_pk PRIMARY KEY (id),
	CONSTRAINT dues_item_campaign_fk FOREIGN KEY (campaign_id) REFERENCES dues_campaign (id),
	CONSTRAINT dues_item_member_uk UNIQUE (campaign_id, account_id),
	CONSTRAINT dues_item_amount_ck CHECK (amount_due >= 0 AND paid_amount >= 0 AND paid_amount <= amount_due),
	CONSTRAINT dues_item_kind_ck CHECK (exemption_kind IN ('EXEMPT', 'REDUCED')),
	CONSTRAINT dues_item_exemption_ck CHECK ((exemption_kind IS NULL AND exemption_reason IS NULL
			AND exemption_by IS NULL AND exemption_at IS NULL)
		OR (exemption_kind IS NOT NULL AND exemption_reason IS NOT NULL AND exemption_by IS NOT NULL
			AND exemption_at IS NOT NULL)),
	CONSTRAINT dues_item_exempt_ck CHECK (exemption_kind IS DISTINCT FROM 'EXEMPT' OR amount_due = 0)
);

CREATE INDEX dues_item_account_ix ON dues_item (account_id);

CREATE TABLE dues_payment (
	id UUID NOT NULL,
	item_id UUID NOT NULL,
	amount BIGINT NOT NULL,
	paid_on DATE NOT NULL,
	confirmed_by UUID NOT NULL,
	confirmed_at TIMESTAMP WITH TIME ZONE NOT NULL,
	transaction_id UUID NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT dues_payment_pk PRIMARY KEY (id),
	CONSTRAINT dues_payment_item_fk FOREIGN KEY (item_id) REFERENCES dues_item (id),
	CONSTRAINT dues_payment_transaction_fk FOREIGN KEY (transaction_id) REFERENCES fin_transaction (id),
	CONSTRAINT dues_payment_transaction_uk UNIQUE (transaction_id),
	CONSTRAINT dues_payment_amount_ck CHECK (amount > 0)
);

CREATE INDEX dues_payment_item_ix ON dues_payment (item_id);

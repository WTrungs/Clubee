CREATE TABLE advance (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	fund_id UUID NOT NULL,
	requester_id UUID NOT NULL,
	amount BIGINT NOT NULL,
	purpose VARCHAR(500) NOT NULL,
	category VARCHAR(30) NOT NULL,
	settle_by DATE NOT NULL,
	status VARCHAR(20) NOT NULL,
	approver_id UUID,
	decided_at TIMESTAMP WITH TIME ZONE,
	rejection_reason VARCHAR(500),
	disbursed_by UUID,
	disbursed_on DATE,
	disbursement_tx_id UUID,
	pending_lines INTEGER NOT NULL,
	confirmed_amount BIGINT NOT NULL,
	closure_kind VARCHAR(10),
	closure_amount BIGINT,
	closure_tx_id UUID,
	closed_by UUID,
	closed_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT advance_pk PRIMARY KEY (id),
	CONSTRAINT advance_fund_fk FOREIGN KEY (fund_id) REFERENCES fund (id),
	CONSTRAINT advance_disbursement_fk FOREIGN KEY (disbursement_tx_id) REFERENCES fin_transaction (id),
	CONSTRAINT advance_closure_tx_fk FOREIGN KEY (closure_tx_id) REFERENCES fin_transaction (id),
	CONSTRAINT advance_amount_ck CHECK (amount > 0 AND amount <= 1000000000),
	CONSTRAINT advance_category_ck CHECK (category IN ('EQUIPMENT', 'VENUE', 'PRINTING', 'FOOD', 'TRAVEL',
		'OTHER_EXPENSE')),
	CONSTRAINT advance_status_ck CHECK (status IN ('PROPOSED', 'APPROVED', 'DISBURSED', 'PARTIALLY_SETTLED',
		'SETTLED', 'REJECTED')),
	CONSTRAINT advance_lines_ck CHECK (pending_lines >= 0 AND confirmed_amount >= 0),
	CONSTRAINT advance_disbursed_ck CHECK (status IN ('PROPOSED', 'APPROVED', 'REJECTED')
		OR (disbursed_by IS NOT NULL AND disbursed_on IS NOT NULL AND disbursement_tx_id IS NOT NULL)),
	CONSTRAINT advance_decided_ck CHECK (status = 'PROPOSED' OR (approver_id IS NOT NULL AND decided_at IS NOT NULL)),
	CONSTRAINT advance_rejected_ck CHECK (status <> 'REJECTED' OR rejection_reason IS NOT NULL),
	CONSTRAINT advance_closure_kind_ck CHECK (closure_kind IN ('REFUND', 'TOP_UP', 'EXACT')),
	CONSTRAINT advance_closure_ck CHECK ((status <> 'SETTLED' AND closure_kind IS NULL)
		OR (status = 'SETTLED' AND closure_kind IS NOT NULL AND closure_amount IS NOT NULL AND closed_by IS NOT NULL
			AND closed_at IS NOT NULL)),
	CONSTRAINT advance_closure_amount_ck CHECK (closure_amount IS NULL OR closure_amount >= 0),
	CONSTRAINT advance_closure_tx_ck CHECK (closure_kind IS NULL OR (closure_kind = 'EXACT') = (closure_tx_id IS NULL))
);

CREATE INDEX advance_club_ix ON advance (club_id, created_at);

CREATE INDEX advance_requester_ix ON advance (club_id, requester_id, status);

CREATE INDEX advance_fund_ix ON advance (fund_id, status);

CREATE TABLE advance_line (
	id UUID NOT NULL,
	advance_id UUID NOT NULL,
	amount BIGINT NOT NULL,
	description VARCHAR(200) NOT NULL,
	spent_on DATE NOT NULL,
	status VARCHAR(10) NOT NULL,
	submitted_at TIMESTAMP WITH TIME ZONE NOT NULL,
	decided_by UUID,
	decided_at TIMESTAMP WITH TIME ZONE,
	note VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT advance_line_pk PRIMARY KEY (id),
	CONSTRAINT advance_line_advance_fk FOREIGN KEY (advance_id) REFERENCES advance (id),
	CONSTRAINT advance_line_amount_ck CHECK (amount > 0 AND amount <= 1000000000),
	CONSTRAINT advance_line_status_ck CHECK (status IN ('SUBMITTED', 'CONFIRMED', 'RETURNED')),
	CONSTRAINT advance_line_decision_ck CHECK ((status = 'SUBMITTED' AND decided_by IS NULL AND decided_at IS NULL)
		OR (status <> 'SUBMITTED' AND decided_by IS NOT NULL AND decided_at IS NOT NULL)),
	CONSTRAINT advance_line_note_ck CHECK (status <> 'RETURNED' OR note IS NOT NULL)
);

CREATE INDEX advance_line_advance_ix ON advance_line (advance_id);

ALTER TABLE fin_transaction
	ADD CONSTRAINT fin_transaction_advance_fk FOREIGN KEY (advance_id) REFERENCES advance (id);

CREATE INDEX fin_transaction_advance_ix ON fin_transaction (advance_id) WHERE advance_id IS NOT NULL;

ALTER TABLE fin_attachment
	ADD CONSTRAINT fin_attachment_line_fk FOREIGN KEY (advance_line_id) REFERENCES advance_line (id);

CREATE INDEX fin_attachment_line_ix ON fin_attachment (advance_line_id) WHERE advance_line_id IS NOT NULL;

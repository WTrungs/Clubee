ALTER TABLE asset_loan
	ADD COLUMN program_type VARCHAR(20),
	ADD COLUMN program_id UUID,
	ADD COLUMN program_name VARCHAR(200),
	ADD COLUMN withdrawn_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE asset_loan DROP CONSTRAINT asset_loan_status_ck;

ALTER TABLE asset_loan
	ADD CONSTRAINT asset_loan_status_ck
		CHECK (status IN ('PENDING', 'ON_LOAN', 'RETURNED', 'REJECTED', 'WITHDRAWN')),
	ADD CONSTRAINT asset_loan_withdrawn_ck CHECK ((status = 'WITHDRAWN') = (withdrawn_at IS NOT NULL)),
	ADD CONSTRAINT asset_loan_program_type_ck CHECK (program_type IN ('EVENT', 'SESSION')),
	ADD CONSTRAINT asset_loan_program_ck CHECK (
		(program_type IS NULL) = (program_id IS NULL) AND (program_type IS NULL) = (program_name IS NULL));

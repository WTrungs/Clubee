CREATE TABLE account_token (
	id UUID NOT NULL,
	account_id UUID NOT NULL,
	purpose VARCHAR(30) NOT NULL,
	token_hash VARCHAR(64) NOT NULL,
	new_email VARCHAR(254),
	expires_at TIMESTAMP WITH TIME ZONE,
	used_at TIMESTAMP WITH TIME ZONE,
	revoked_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT account_token_pk PRIMARY KEY (id),
	CONSTRAINT account_token_account_fk FOREIGN KEY (account_id) REFERENCES account (id),
	CONSTRAINT account_token_purpose_ck CHECK (purpose IN ('VERIFY_EMAIL', 'CHANGE_EMAIL', 'RESET_PASSWORD'))
);

CREATE UNIQUE INDEX account_token_hash_ux ON account_token (token_hash);
CREATE INDEX account_token_account_ix ON account_token (account_id, purpose);

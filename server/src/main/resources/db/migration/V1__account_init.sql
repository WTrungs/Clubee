CREATE TABLE account (
	id UUID NOT NULL,
	email VARCHAR(254) NOT NULL,
	full_name VARCHAR(100) NOT NULL,
	password_hash VARCHAR(100) NOT NULL,
	avatar_url VARCHAR(500),
	status VARCHAR(30) NOT NULL,
	account_type VARCHAR(20) NOT NULL,
	last_login_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT account_pk PRIMARY KEY (id),
	CONSTRAINT account_status_ck CHECK (status IN ('PENDING_VERIFICATION', 'ACTIVE', 'LOCKED')),
	CONSTRAINT account_type_ck CHECK (account_type IN ('USER', 'ADMIN'))
);

CREATE UNIQUE INDEX account_email_ux ON account (LOWER(email));

CREATE TABLE notification_device_token (
	id UUID NOT NULL,
	account_id UUID NOT NULL,
	token VARCHAR(4096) NOT NULL,
	platform VARCHAR(20) NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT notification_device_token_pk PRIMARY KEY (id),
	CONSTRAINT notification_device_token_ux UNIQUE (token),
	CONSTRAINT notification_device_token_platform_ck CHECK (platform IN ('ANDROID'))
);

CREATE INDEX notification_device_token_account_ix ON notification_device_token (account_id);

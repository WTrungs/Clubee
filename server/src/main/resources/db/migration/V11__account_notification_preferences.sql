ALTER TABLE account
	ADD COLUMN notification_channels VARCHAR(20),
	ADD COLUMN notification_version BIGINT NOT NULL DEFAULT 0,
	ADD COLUMN notification_updated_at TIMESTAMP WITH TIME ZONE,
	ADD CONSTRAINT account_notification_channels_ck CHECK
		(notification_channels IS NULL OR notification_channels ~ '^[01]{20}$');

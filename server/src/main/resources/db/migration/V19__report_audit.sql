CREATE TABLE business_audit_log (
	id UUID PRIMARY KEY,
	club_id UUID NOT NULL,
	actor_id UUID NOT NULL,
	action VARCHAR(100) NOT NULL,
	target_type VARCHAR(100) NOT NULL,
	target_id UUID NOT NULL,
	reason VARCHAR(500),
	before_value TEXT,
	after_value TEXT,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL
);
CREATE INDEX business_audit_log_club_time_ix ON business_audit_log (club_id, created_at DESC);

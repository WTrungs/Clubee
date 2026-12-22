CREATE TABLE account_admin_event (
	id UUID PRIMARY KEY,
	target_id UUID NOT NULL,
	actor_id UUID NOT NULL,
	action VARCHAR(30) NOT NULL,
	before_status VARCHAR(30),
	after_status VARCHAR(30),
	reason VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX account_admin_event_target_ix ON account_admin_event (target_id, created_at DESC);

CREATE TABLE system_error_observation (
	id UUID PRIMARY KEY,
	observed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX system_error_observation_time_ix ON system_error_observation (observed_at);
CREATE TABLE system_error_observation_start (
	id INTEGER PRIMARY KEY CHECK (id = 1),
	started_at TIMESTAMP WITH TIME ZONE NOT NULL
);
INSERT INTO system_error_observation_start (id, started_at) VALUES (1, CURRENT_TIMESTAMP);

CREATE TABLE presidency_transfer_request (
	id UUID PRIMARY KEY,
	club_id UUID NOT NULL,
	requested_by UUID NOT NULL,
	reason VARCHAR(500) NOT NULL,
	status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'COMPLETED')),
	resolved_by UUID,
	successor_id UUID,
	resolved_at TIMESTAMP WITH TIME ZONE,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CHECK ((status = 'PENDING' AND resolved_by IS NULL AND successor_id IS NULL AND resolved_at IS NULL)
		OR (status = 'COMPLETED' AND resolved_by IS NOT NULL AND successor_id IS NOT NULL AND resolved_at IS NOT NULL))
);
CREATE INDEX presidency_transfer_pending_ix ON presidency_transfer_request (status, created_at);

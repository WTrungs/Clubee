ALTER TABLE event_staff DROP CONSTRAINT IF EXISTS event_staff_kind_ck;
ALTER TABLE event_staff ADD CONSTRAINT event_staff_kind_ck
	CHECK (kind IN ('MEMBER', 'COLLABORATOR', 'CO_HOST'));
ALTER TABLE event_staff ADD COLUMN IF NOT EXISTS source_club_id UUID;

CREATE TABLE event_cohost (
	id UUID NOT NULL,
	event_id UUID NOT NULL,
	host_club_id UUID NOT NULL,
	cohost_club_id UUID NOT NULL,
	cohost_club_name VARCHAR(150) NOT NULL,
	status VARCHAR(20) NOT NULL,
	message VARCHAR(500) NOT NULL DEFAULT '',
	invited_by UUID NOT NULL,
	invited_at TIMESTAMP WITH TIME ZONE NOT NULL,
	decided_by UUID,
	decided_at TIMESTAMP WITH TIME ZONE,
	decision_note VARCHAR(500),
	removed_by UUID,
	removed_at TIMESTAMP WITH TIME ZONE,
	remove_reason VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT event_cohost_pk PRIMARY KEY (id),
	CONSTRAINT event_cohost_event_fk FOREIGN KEY (event_id) REFERENCES club_event (id),
	CONSTRAINT event_cohost_status_ck CHECK (status IN ('SENT', 'ACCEPTED', 'DECLINED', 'REMOVED'))
);

CREATE UNIQUE INDEX event_cohost_active_uk
	ON event_cohost (event_id, cohost_club_id)
	WHERE status IN ('SENT', 'ACCEPTED');
CREATE INDEX event_cohost_event_ix ON event_cohost (event_id, invited_at DESC);
CREATE INDEX event_cohost_club_ix ON event_cohost (cohost_club_id, invited_at DESC);

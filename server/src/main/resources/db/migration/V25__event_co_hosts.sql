CREATE TABLE event_co_host (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    host_club_id UUID NOT NULL,
    guest_club_id UUID NOT NULL,
    guest_club_name VARCHAR(150) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SENT', 'ACCEPTED', 'DECLINED', 'REMOVED')),
    message VARCHAR(500) NOT NULL,
    invited_by UUID NOT NULL,
    invited_at TIMESTAMPTZ NOT NULL,
    decided_by UUID,
    decided_at TIMESTAMPTZ,
    decision_note VARCHAR(500),
    removed_at TIMESTAMPTZ,
    remove_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL,
    CHECK (host_club_id <> guest_club_id),
    CHECK ((status = 'SENT' AND decided_by IS NULL AND decided_at IS NULL)
        OR (status <> 'SENT' AND decided_by IS NOT NULL AND decided_at IS NOT NULL)),
    CHECK ((status = 'REMOVED' AND removed_at IS NOT NULL AND char_length(remove_reason) BETWEEN 5 AND 500)
        OR (status <> 'REMOVED' AND removed_at IS NULL AND remove_reason IS NULL))
);
CREATE UNIQUE INDEX event_co_host_active_ux ON event_co_host (event_id, guest_club_id)
    WHERE status IN ('SENT', 'ACCEPTED');
CREATE INDEX event_co_host_guest_ix ON event_co_host (guest_club_id, invited_at DESC);

ALTER TABLE event_staff DROP CONSTRAINT event_staff_kind_ck;
ALTER TABLE event_staff ADD COLUMN co_host_id UUID REFERENCES event_co_host(id);
ALTER TABLE event_staff ADD CONSTRAINT event_staff_kind_ck CHECK (kind IN ('MEMBER', 'COLLABORATOR', 'CO_HOST'));
ALTER TABLE event_staff ADD CONSTRAINT event_staff_co_host_ck CHECK ((kind = 'CO_HOST') = (co_host_id IS NOT NULL));

DROP INDEX event_staff_active_uk;
CREATE UNIQUE INDEX event_staff_active_uk ON event_staff (subcommittee_id, account_id) WHERE left_at IS NULL;

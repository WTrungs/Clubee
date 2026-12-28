CREATE TABLE member_leave_request (
    id UUID PRIMARY KEY,
    club_id UUID NOT NULL,
    membership_id UUID NOT NULL REFERENCES membership(id),
    account_id UUID NOT NULL,
    reason VARCHAR(500) NOT NULL CHECK (length(trim(reason)) BETWEEN 5 AND 500),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'CLOSED')),
    decided_by UUID,
    decided_at TIMESTAMP WITH TIME ZONE,
    decision_note VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    CONSTRAINT member_leave_decision_ck CHECK ((status = 'PENDING' AND decided_by IS NULL AND decided_at IS NULL)
        OR (status <> 'PENDING' AND decided_by IS NOT NULL AND decided_at IS NOT NULL)),
    CONSTRAINT member_leave_reject_ck CHECK (status <> 'REJECTED' OR decision_note IS NOT NULL AND length(trim(decision_note)) BETWEEN 5 AND 500)
);
CREATE UNIQUE INDEX member_leave_pending_ux ON member_leave_request(membership_id) WHERE status = 'PENDING';
CREATE INDEX member_leave_club_ix ON member_leave_request(club_id, status, created_at, id);

CREATE TABLE membership_status_change (
    id UUID PRIMARY KEY,
    club_id UUID NOT NULL,
    membership_id UUID NOT NULL REFERENCES membership(id),
    actor_id UUID NOT NULL,
    actor_name VARCHAR(100) NOT NULL,
    from_status VARCHAR(20) NOT NULL CHECK (from_status IN ('ACTIVE', 'ON_LEAVE')),
    to_status VARCHAR(20) NOT NULL CHECK (to_status IN ('ACTIVE', 'ON_LEAVE')),
    reason VARCHAR(500),
    changed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    CONSTRAINT membership_status_change_ck CHECK (from_status <> to_status)
);
CREATE INDEX membership_status_history_ix ON membership_status_change(membership_id, changed_at, id);

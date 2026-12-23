CREATE TABLE org_department (
    id UUID PRIMARY KEY,
    club_id UUID NOT NULL,
    term_id UUID NOT NULL,
    name VARCHAR(80) NOT NULL,
    description VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'CLOSED')),
    closed_on DATE,
    close_reason VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    CONSTRAINT org_department_closure_ck CHECK (
        (status = 'ACTIVE' AND closed_on IS NULL AND close_reason IS NULL)
        OR (status = 'CLOSED' AND closed_on IS NOT NULL AND close_reason IS NOT NULL)
    )
);
CREATE INDEX org_department_club_term_status_ix ON org_department (club_id, term_id, status);

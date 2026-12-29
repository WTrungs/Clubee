CREATE TABLE term_handover (
    id UUID PRIMARY KEY,
    club_id UUID NOT NULL,
    from_term_id UUID NOT NULL REFERENCES term(id),
    to_term_id UUID NOT NULL REFERENCES term(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'COMPLETED')),
    started_by UUID NOT NULL,
    actor_name VARCHAR(255) NOT NULL,
    appointments JSONB NOT NULL DEFAULT '[]',
    revision BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    CHECK (from_term_id <> to_term_id),
    CHECK (jsonb_typeof(appointments) = 'array' AND jsonb_array_length(appointments) <= 60)
);
CREATE UNIQUE INDEX term_handover_open_ux ON term_handover(club_id) WHERE status = 'OPEN';
CREATE INDEX term_handover_terms_ix ON term_handover(club_id, from_term_id, to_term_id);

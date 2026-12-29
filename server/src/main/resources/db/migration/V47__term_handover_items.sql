CREATE TABLE term_handover_item (
    id UUID PRIMARY KEY,
    club_id UUID NOT NULL,
    handover_id UUID NOT NULL REFERENCES term_handover(id),
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('FUND', 'ADVANCE', 'EVENT', 'TASK', 'DOCUMENTS', 'ASSETS')),
    ref_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'RESOLVED')),
    title VARCHAR(300) NOT NULL,
    payload JSONB NOT NULL CHECK (jsonb_typeof(payload) = 'object'),
    source_revisions JSONB NOT NULL CHECK (jsonb_typeof(source_revisions) = 'array'),
    sort_key TEXT NOT NULL,
    note TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    UNIQUE (handover_id, kind, ref_id)
);
CREATE INDEX term_handover_item_list_ix ON term_handover_item(club_id, handover_id, kind, status);

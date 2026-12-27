CREATE TABLE term_history (
    term_id UUID PRIMARY KEY REFERENCES term(id),
    club_id UUID NOT NULL,
    captured_at TIMESTAMP WITH TIME ZONE NOT NULL,
    payload JSONB NOT NULL
);

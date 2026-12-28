ALTER TABLE recruitment_application ADD COLUMN review_revision bigint NOT NULL DEFAULT 0;
ALTER TABLE recruitment_application ADD CONSTRAINT recruitment_application_revision_ck CHECK (review_revision >= 0);

CREATE TABLE recruitment_round_result (
    id uuid PRIMARY KEY,
    recruitment_id uuid NOT NULL,
    application_id uuid NOT NULL,
    round_id uuid NOT NULL,
    round_name varchar(80) NOT NULL,
    outcome varchar(4) NOT NULL,
    score integer,
    note varchar(1000) NOT NULL,
    reviewed_by uuid NOT NULL,
    reviewer_name varchar(100) NOT NULL,
    reviewed_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT recruitment_round_result_application_fk FOREIGN KEY (recruitment_id, application_id)
        REFERENCES recruitment_application (recruitment_id, id),
    CONSTRAINT recruitment_round_result_once_uq UNIQUE (application_id, round_id),
    CONSTRAINT recruitment_round_result_outcome_ck CHECK (
        (outcome = 'PASS' AND score IS NOT NULL AND score BETWEEN 0 AND 100)
        OR (outcome = 'FAIL' AND score IS NULL AND length(note) BETWEEN 5 AND 500))
);

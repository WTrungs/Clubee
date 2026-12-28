CREATE TABLE recruitment_scorecard (
    id uuid PRIMARY KEY,
    recruitment_id uuid NOT NULL,
    application_id uuid NOT NULL,
    round_id uuid NOT NULL,
    round_name varchar(80) NOT NULL,
    judge_id uuid NOT NULL,
    judge_name varchar(100) NOT NULL,
    related boolean NOT NULL,
    relation_note varchar(500) NOT NULL,
    declared_at timestamptz NOT NULL,
    scores text NOT NULL,
    comment varchar(1000) NOT NULL,
    conclusion varchar(8),
    submitted_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT recruitment_scorecard_application_fk FOREIGN KEY (recruitment_id, application_id)
        REFERENCES recruitment_application (recruitment_id, id),
    CONSTRAINT recruitment_scorecard_once_uq UNIQUE (application_id, round_id, judge_id),
    CONSTRAINT recruitment_scorecard_relation_ck CHECK (NOT related OR length(relation_note) >= 5),
    CONSTRAINT recruitment_scorecard_conflict_ck CHECK (NOT related OR submitted_at IS NULL),
    CONSTRAINT recruitment_scorecard_conclusion_ck CHECK (conclusion IN ('PASS', 'CONSIDER', 'FAIL')),
    CONSTRAINT recruitment_scorecard_submitted_ck CHECK ((submitted_at IS NULL) = (conclusion IS NULL)
        AND (submitted_at IS NOT NULL OR (scores = '[]' AND comment = '')))
);
CREATE INDEX recruitment_scorecard_recruitment_ix ON recruitment_scorecard (recruitment_id, judge_id);

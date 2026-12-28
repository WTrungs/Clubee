CREATE TABLE recruitment_application (
    id uuid PRIMARY KEY,
    club_id uuid NOT NULL,
    recruitment_id uuid NOT NULL,
    account_id uuid NOT NULL,
    applicant_name varchar(100) NOT NULL,
    status varchar(20) NOT NULL,
    choices text NOT NULL,
    answers text NOT NULL,
    submitted_at timestamptz NOT NULL,
    withdrawn_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT recruitment_application_recruitment_fk FOREIGN KEY (club_id, recruitment_id) REFERENCES recruitment (club_id, id),
    CONSTRAINT recruitment_application_person_uq UNIQUE (recruitment_id, account_id),
    CONSTRAINT recruitment_application_owner_uq UNIQUE (recruitment_id, id),
    CONSTRAINT recruitment_application_status_ck CHECK (status IN ('SUBMITTED', 'WITHDRAWN', 'ELIMINATED', 'ADMITTED', 'RESERVE',
        'NOT_ADMITTED', 'ACCEPTED', 'DECLINED')),
    CONSTRAINT recruitment_application_withdrawn_ck CHECK ((status = 'WITHDRAWN') = (withdrawn_at IS NOT NULL))
);
CREATE INDEX recruitment_application_account_ix ON recruitment_application (account_id, submitted_at DESC);
CREATE INDEX recruitment_application_history_ix ON recruitment_application (club_id, account_id);

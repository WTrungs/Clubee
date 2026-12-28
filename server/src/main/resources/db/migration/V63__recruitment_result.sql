ALTER TABLE recruitment
    ADD COLUMN finalized_at timestamptz,
    ADD COLUMN response_days integer,
    ADD COLUMN reserve_call_count bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT recruitment_finalized_ck CHECK ((finalized_at IS NULL) = (response_days IS NULL)),
    ADD CONSTRAINT recruitment_response_days_ck CHECK (response_days BETWEEN 1 AND 30),
    ADD CONSTRAINT recruitment_reserve_calls_ck CHECK (reserve_call_count >= 0);

ALTER TABLE recruitment_application
    ADD COLUMN outcome_department_id uuid,
    ADD COLUMN outcome_department_name varchar(80),
    ADD COLUMN reserve_order integer,
    ADD COLUMN respond_by timestamptz,
    ADD CONSTRAINT recruitment_application_department_ck CHECK (
        (status IN ('ADMITTED', 'RESERVE', 'ACCEPTED', 'DECLINED')) = (outcome_department_id IS NOT NULL)
        AND (outcome_department_id IS NULL) = (outcome_department_name IS NULL)),
    ADD CONSTRAINT recruitment_application_reserve_ck CHECK ((status = 'RESERVE') = (reserve_order IS NOT NULL) AND (reserve_order IS NULL OR reserve_order >= 1)),
    ADD CONSTRAINT recruitment_application_deadline_ck CHECK ((status IN ('ADMITTED', 'ACCEPTED', 'DECLINED')) = (respond_by IS NOT NULL));
CREATE UNIQUE INDEX recruitment_application_reserve_uq ON recruitment_application (recruitment_id, outcome_department_id, reserve_order)
    WHERE status = 'RESERVE';
CREATE INDEX recruitment_application_deadline_ix ON recruitment_application (respond_by) WHERE status = 'ADMITTED';

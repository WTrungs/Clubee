ALTER TABLE term ADD COLUMN department_plan JSONB NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE term ADD COLUMN preparation_revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE term ADD CONSTRAINT term_plan_array_ck CHECK (jsonb_typeof(department_plan) = 'array');

CREATE UNIQUE INDEX term_preparing_ux ON term (club_id) WHERE status = 'PREPARING';

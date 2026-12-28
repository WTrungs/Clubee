ALTER TABLE position_assignment DROP CONSTRAINT position_assignment_role_ck;
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_role_ck CHECK (role IN ('PRESIDENT', 'VICE_PRESIDENT', 'TREASURER', 'DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD', 'EVENT_LEAD', 'SUBCOMMITTEE_LEAD', 'CUSTOM', 'EVENT_CUSTOM', 'JUDGE'));
ALTER TABLE position_assignment DROP CONSTRAINT position_assignment_scope_type_ck;
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_scope_type_ck CHECK (scope_type IN ('CLUB', 'DEPARTMENT', 'EVENT', 'SUBCOMMITTEE', 'RECRUITMENT'));
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_judge_ck CHECK ((role = 'JUDGE') = (scope_type = 'RECRUITMENT') AND (role <> 'JUDGE' OR (term_id IS NULL AND event_id IS NULL)));
CREATE UNIQUE INDEX position_assignment_live_judge_uq ON position_assignment (club_id, scope_id, account_id) WHERE role = 'JUDGE' AND revoked_at IS NULL;
ALTER TABLE org_club_role ADD CONSTRAINT org_club_role_judge_ck
    CHECK ((template_key IS NOT DISTINCT FROM 'JUDGE') = (scope_type = 'RECRUITMENT'));

CREATE TABLE recruitment (
    id uuid PRIMARY KEY,
    club_id uuid NOT NULL,
    name varchar(120) NOT NULL,
    description text NOT NULL,
    opens_at timestamptz NOT NULL,
    closes_at timestamptz NOT NULL,
    created_by uuid NOT NULL,
    configuration text NOT NULL,
    assignment_revision bigint NOT NULL DEFAULT 0 CHECK (assignment_revision >= 0),
    closed_at timestamptz,
    close_reason varchar(500),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    UNIQUE (club_id, id),
    CHECK (closes_at > opens_at),
    CHECK ((closed_at IS NULL AND close_reason IS NULL) OR (closed_at IS NOT NULL AND length(trim(close_reason)) BETWEEN 5 AND 500))
);
CREATE INDEX recruitment_club_open_idx ON recruitment (club_id, opens_at DESC);
CREATE TABLE recruitment_judge (
    id uuid PRIMARY KEY,
    club_id uuid NOT NULL,
    recruitment_id uuid NOT NULL,
    account_id uuid NOT NULL,
    assigned_by uuid NOT NULL,
    ended_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    FOREIGN KEY (club_id, recruitment_id) REFERENCES recruitment (club_id, id)
);
CREATE UNIQUE INDEX recruitment_judge_live_uq ON recruitment_judge (club_id, recruitment_id, account_id) WHERE ended_at IS NULL;

INSERT INTO org_club_role (id, club_id, template_key, name, role_level, scope_type, color, created_at, updated_at, version, configuration_revision)
SELECT gen_random_uuid(), c.id, 'JUDGE',
    available.name,
    5, 'RECRUITMENT', 'violet', now(), now(), 0, 0
FROM club c
CROSS JOIN LATERAL (
    SELECT CASE WHEN candidate.n = 0 THEN 'Giám khảo' ELSE 'Giám khảo (' || candidate.n || ')' END AS name
    FROM generate_series(0, (SELECT count(*)::integer + 1 FROM org_club_role r WHERE r.club_id = c.id)) AS candidate(n)
    WHERE NOT EXISTS (
        SELECT 1 FROM org_club_role r WHERE r.club_id = c.id AND r.archived_at IS NULL
            AND lower(r.name) = lower(CASE WHEN candidate.n = 0 THEN 'Giám khảo' ELSE 'Giám khảo (' || candidate.n || ')' END)
    )
    ORDER BY candidate.n LIMIT 1
) available
WHERE NOT EXISTS (SELECT 1 FROM org_club_role r WHERE r.club_id = c.id AND r.template_key = 'JUDGE' AND r.archived_at IS NULL);
INSERT INTO org_role_permission (id, role_id, permission_code, created_at, updated_at, version)
SELECT gen_random_uuid(), r.id, 'REC-01', now(), now(), 0 FROM org_club_role r
WHERE r.template_key = 'JUDGE' AND r.archived_at IS NULL AND NOT EXISTS (SELECT 1 FROM org_role_permission p WHERE p.role_id = r.id AND p.permission_code = 'REC-01');

CREATE TABLE org_club_role (
    id UUID PRIMARY KEY,
    club_id UUID NOT NULL,
    template_key VARCHAR(30) NOT NULL,
    name VARCHAR(100) NOT NULL,
    role_level INTEGER NOT NULL CHECK (role_level > 0),
    scope_type VARCHAR(20) NOT NULL,
    color VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    UNIQUE (club_id, template_key),
    UNIQUE (club_id, id)
);
CREATE TABLE org_role_permission (
    id UUID PRIMARY KEY,
    role_id UUID NOT NULL REFERENCES org_club_role(id),
    permission_code VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    UNIQUE (role_id, permission_code)
);
CREATE TEMPORARY TABLE org_migration_templates (
    template_key VARCHAR(30), name VARCHAR(100), role_level INTEGER,
    scope_type VARCHAR(20), color VARCHAR(20), permissions TEXT[]
) ON COMMIT DROP;
INSERT INTO org_migration_templates VALUES
('PRESIDENT', 'Chủ nhiệm', 1, 'CLUB', 'navy', ARRAY['CLB-01', 'CLB-02', 'CLB-03', 'CLB-04', 'CLB-05', 'CLB-06', 'CLB-07', 'MEM-01', 'MEM-02', 'MEM-03', 'MEM-04', 'MEM-05', 'MEM-06', 'MEM-07', 'MEM-08', 'MEM-09', 'MEM-10', 'MEM-11', 'MEM-12', 'ORG-01', 'ORG-02', 'ORG-03', 'ORG-04', 'ORG-11', 'ORG-12', 'TERM-01', 'TERM-02', 'TERM-03', 'TERM-04', 'TERM-05', 'TERM-06', 'REC-01', 'REC-02', 'REC-03', 'REC-04', 'REC-05', 'REC-06', 'REC-07', 'REC-08', 'ATT-01', 'ATT-02', 'ATT-03', 'ATT-04', 'ATT-05', 'ATT-06', 'ATT-07', 'ATT-08', 'EVT-01', 'EVT-02', 'EVT-03', 'EVT-04', 'EVT-05', 'EVT-06', 'EVT-07', 'EVT-08', 'EVT-09', 'EVT-10', 'EVT-11', 'EVT-12', 'EVT-13', 'TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07', 'FIN-01', 'FIN-04', 'FIN-06', 'FIN-07', 'FIN-08', 'FIN-13', 'FIN-14', 'FIN-15', 'AST-01', 'AST-02', 'AST-03', 'AST-04', 'AST-05', 'DOC-01', 'DOC-02', 'DOC-03', 'DOC-04', 'NOT-01', 'NOT-02', 'KPI-01', 'KPI-02', 'KPI-03', 'KPI-04', 'RPT-01', 'RPT-02', 'RPT-03', 'RPT-04', 'ORG-05', 'ORG-06', 'ORG-07', 'ORG-08', 'ORG-09', 'ORG-10']::text[]),
('VICE_PRESIDENT', 'Phó chủ nhiệm', 2, 'CLUB', 'blue', ARRAY['CLB-01', 'CLB-02', 'CLB-03', 'CLB-04', 'CLB-05', 'CLB-06', 'CLB-07', 'MEM-01', 'MEM-02', 'MEM-03', 'MEM-04', 'MEM-05', 'MEM-06', 'MEM-07', 'MEM-08', 'MEM-09', 'MEM-10', 'MEM-11', 'MEM-12', 'ORG-01', 'ORG-02', 'ORG-03', 'ORG-04', 'ORG-11', 'ORG-12', 'TERM-01', 'TERM-02', 'TERM-03', 'TERM-04', 'TERM-05', 'TERM-06', 'REC-01', 'REC-02', 'REC-03', 'REC-04', 'REC-05', 'REC-06', 'REC-07', 'REC-08', 'ATT-01', 'ATT-02', 'ATT-03', 'ATT-04', 'ATT-05', 'ATT-06', 'ATT-07', 'ATT-08', 'EVT-01', 'EVT-02', 'EVT-03', 'EVT-04', 'EVT-05', 'EVT-06', 'EVT-07', 'EVT-08', 'EVT-09', 'EVT-10', 'EVT-11', 'EVT-12', 'EVT-13', 'TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07', 'FIN-01', 'FIN-04', 'FIN-06', 'FIN-07', 'FIN-08', 'FIN-13', 'FIN-14', 'FIN-15', 'AST-01', 'AST-02', 'AST-03', 'AST-04', 'AST-05', 'DOC-01', 'DOC-02', 'DOC-03', 'DOC-04', 'NOT-01', 'NOT-02', 'KPI-01', 'KPI-02', 'KPI-03', 'KPI-04', 'RPT-01', 'RPT-02', 'RPT-03', 'RPT-04', 'ORG-05', 'ORG-06', 'ORG-07', 'ORG-08', 'ORG-09', 'ORG-10']::text[]),
('TREASURER', 'Thủ quỹ', 2, 'CLUB', 'green', ARRAY['CLB-01', 'CLB-02', 'CLB-03', 'CLB-04', 'CLB-05', 'CLB-06', 'CLB-07', 'MEM-01', 'MEM-02', 'MEM-03', 'MEM-04', 'MEM-05', 'MEM-06', 'MEM-07', 'MEM-08', 'MEM-09', 'MEM-10', 'MEM-11', 'MEM-12', 'ORG-01', 'ORG-02', 'ORG-03', 'ORG-04', 'ORG-11', 'ORG-12', 'TERM-01', 'TERM-02', 'TERM-03', 'TERM-04', 'TERM-05', 'TERM-06', 'REC-01', 'REC-02', 'REC-03', 'REC-04', 'REC-05', 'REC-06', 'REC-07', 'REC-08', 'ATT-01', 'ATT-02', 'ATT-03', 'ATT-04', 'ATT-05', 'ATT-06', 'ATT-07', 'ATT-08', 'EVT-01', 'EVT-02', 'EVT-03', 'EVT-04', 'EVT-05', 'EVT-06', 'EVT-07', 'EVT-08', 'EVT-09', 'EVT-10', 'EVT-11', 'EVT-12', 'EVT-13', 'TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07', 'FIN-01', 'FIN-04', 'FIN-06', 'FIN-07', 'FIN-08', 'FIN-13', 'FIN-14', 'FIN-15', 'AST-01', 'AST-02', 'AST-03', 'AST-04', 'AST-05', 'DOC-01', 'DOC-02', 'DOC-03', 'DOC-04', 'NOT-01', 'NOT-02', 'KPI-01', 'KPI-02', 'KPI-03', 'KPI-04', 'RPT-01', 'RPT-02', 'RPT-03', 'RPT-04', 'FIN-02', 'FIN-03', 'FIN-05', 'FIN-09', 'FIN-10', 'FIN-11', 'FIN-12']::text[]),
('DEPARTMENT_HEAD', 'Trưởng ban', 3, 'DEPARTMENT', 'teal', ARRAY['MEM-01', 'MEM-04', 'TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07', 'ATT-01', 'ATT-02', 'ATT-03', 'ATT-04', 'ATT-05', 'ATT-06', 'ATT-07', 'ATT-08', 'NOT-01', 'NOT-02', 'DOC-01', 'DOC-02', 'DOC-03', 'FIN-01', 'FIN-07', 'RPT-02']::text[]),
('DEPARTMENT_VICE_HEAD', 'Phó ban', 3, 'DEPARTMENT', 'slate', ARRAY['MEM-01', 'MEM-04', 'TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07', 'ATT-01', 'ATT-02', 'ATT-03', 'ATT-04', 'ATT-05', 'ATT-06', 'ATT-07', 'ATT-08', 'NOT-01', 'NOT-02', 'DOC-01', 'DOC-02', 'DOC-03', 'FIN-01', 'FIN-07', 'RPT-02']::text[]),
('EVENT_LEAD', 'Trưởng BTC', 3, 'EVENT', 'amber', ARRAY['MEM-01', 'EVT-02', 'EVT-04', 'EVT-06', 'EVT-07', 'EVT-08', 'EVT-09', 'EVT-10', 'EVT-11', 'EVT-12', 'TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07', 'ATT-08', 'NOT-01', 'NOT-02', 'DOC-01', 'DOC-02', 'DOC-03', 'FIN-01', 'FIN-07', 'FIN-15', 'RPT-03']::text[]),
('SUBCOMMITTEE_LEAD', 'Trưởng tiểu ban', 4, 'SUBCOMMITTEE', 'orange', ARRAY['EVT-07', 'TASK-01', 'TASK-02', 'TASK-03', 'TASK-04', 'TASK-05', 'TASK-06', 'TASK-07']::text[]);
INSERT INTO org_club_role (id, club_id, template_key, name, role_level, scope_type, color, created_at, updated_at, version)
SELECT gen_random_uuid(), c.id, t.template_key, t.name, t.role_level, t.scope_type, t.color, now(), now(), 0
FROM club c CROSS JOIN org_migration_templates t;
INSERT INTO org_role_permission (id, role_id, permission_code, created_at, updated_at, version)
SELECT gen_random_uuid(), r.id, p.code, now(), now(), 0
FROM org_club_role r JOIN org_migration_templates t ON t.template_key = r.template_key
CROSS JOIN LATERAL unnest(t.permissions) AS p(code);
ALTER TABLE position_assignment ADD COLUMN club_role_id UUID;
UPDATE position_assignment p SET club_role_id = r.id
FROM org_club_role r WHERE r.club_id = p.club_id AND r.template_key = p.role;
ALTER TABLE position_assignment ALTER COLUMN club_role_id SET NOT NULL;
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_club_role_fk
    FOREIGN KEY (club_id, club_role_id) REFERENCES org_club_role(club_id, id);

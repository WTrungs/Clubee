ALTER TABLE position_assignment ADD COLUMN term_id UUID;
ALTER TABLE position_assignment ADD COLUMN revoked_on DATE;

WITH candidates AS (
    SELECT p.id, (array_agg(t.id))[1] AS term_id
    FROM position_assignment p
    JOIN term t ON t.club_id = p.club_id
        AND p.start_on >= t.start_on AND p.start_on <= t.end_on
        AND p.end_on >= p.start_on AND p.end_on <= t.end_on
    WHERE p.role IN ('PRESIDENT', 'VICE_PRESIDENT', 'TREASURER',
        'DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD', 'CUSTOM')
    GROUP BY p.id
    HAVING count(*) = 1
)
UPDATE position_assignment p SET term_id = c.term_id
FROM candidates c WHERE p.id = c.id;

CREATE INDEX position_assignment_term_ix ON position_assignment (club_id, term_id);

ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_revoked_on_ck
    CHECK (revoked_on IS NULL OR (revoked_at IS NOT NULL AND end_on IS NOT NULL
        AND revoked_on <= end_on AND revoked_on >= start_on - 1));

ALTER TABLE membership ADD COLUMN main_department_id UUID;

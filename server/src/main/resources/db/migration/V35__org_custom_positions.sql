ALTER TABLE position_assignment DROP CONSTRAINT position_assignment_role_ck;
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_role_ck
    CHECK (role IN ('PRESIDENT', 'VICE_PRESIDENT', 'TREASURER', 'DEPARTMENT_HEAD',
        'DEPARTMENT_VICE_HEAD', 'EVENT_LEAD', 'SUBCOMMITTEE_LEAD', 'CUSTOM'));
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_custom_scope_ck
    CHECK (role <> 'CUSTOM' OR (scope_type IN ('CLUB', 'DEPARTMENT')
        AND (scope_type <> 'CLUB' OR scope_id = club_id)));

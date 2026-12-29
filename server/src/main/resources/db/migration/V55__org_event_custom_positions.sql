ALTER TABLE position_assignment DROP CONSTRAINT position_assignment_role_ck;
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_role_ck
    CHECK (role IN ('PRESIDENT', 'VICE_PRESIDENT', 'TREASURER', 'DEPARTMENT_HEAD',
        'DEPARTMENT_VICE_HEAD', 'EVENT_LEAD', 'SUBCOMMITTEE_LEAD', 'CUSTOM', 'EVENT_CUSTOM'));
ALTER TABLE position_assignment ADD CONSTRAINT position_assignment_event_custom_ck
    CHECK (role <> 'EVENT_CUSTOM' OR (scope_type IN ('EVENT', 'SUBCOMMITTEE')
        AND event_id IS NOT NULL AND term_id IS NULL AND end_on IS NOT NULL
        AND end_on >= start_on AND (scope_type <> 'EVENT' OR scope_id = event_id)));

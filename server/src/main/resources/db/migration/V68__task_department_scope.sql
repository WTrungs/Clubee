ALTER TABLE club_task DROP CONSTRAINT club_task_scope_ck;

ALTER TABLE club_task ADD CONSTRAINT club_task_scope_ck
	CHECK (scope_type IN ('CLUB', 'DEPARTMENT', 'EVENT', 'SUBCOMMITTEE'));

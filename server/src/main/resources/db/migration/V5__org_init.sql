CREATE TABLE position_assignment (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	account_id UUID NOT NULL,
	role VARCHAR(30) NOT NULL,
	scope_type VARCHAR(20) NOT NULL,
	scope_id UUID NOT NULL,
	start_on DATE NOT NULL,
	end_on DATE,
	assigned_by UUID NOT NULL,
	revoked_at TIMESTAMP WITH TIME ZONE,
	revoke_reason VARCHAR(500),
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT position_assignment_pk PRIMARY KEY (id),
	CONSTRAINT position_assignment_role_ck CHECK (role IN ('PRESIDENT', 'VICE_PRESIDENT', 'TREASURER',
		'DEPARTMENT_HEAD', 'DEPARTMENT_VICE_HEAD', 'EVENT_LEAD', 'SUBCOMMITTEE_LEAD')),
	CONSTRAINT position_assignment_scope_type_ck CHECK (scope_type IN ('CLUB', 'DEPARTMENT', 'EVENT', 'SUBCOMMITTEE')),
	CONSTRAINT position_assignment_revoke_ck CHECK (revoked_at IS NOT NULL OR revoke_reason IS NULL)
);

CREATE INDEX position_assignment_holder_ix ON position_assignment (club_id, account_id);

CREATE INDEX position_assignment_role_ix ON position_assignment (club_id, role);

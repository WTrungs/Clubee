ALTER TABLE org_role_permission ADD COLUMN enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE org_club_role ADD COLUMN configuration_revision BIGINT NOT NULL DEFAULT 0;

CREATE TABLE org_permission_group (
    id UUID PRIMARY KEY,
    club_id UUID NOT NULL,
    name VARCHAR(50) NOT NULL,
    permission_codes TEXT NOT NULL,
    created_by UUID NOT NULL,
    archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL
);
CREATE INDEX org_permission_group_club_ix ON org_permission_group (club_id) WHERE archived_at IS NULL;

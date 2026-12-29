ALTER TABLE org_club_role ALTER COLUMN template_key DROP NOT NULL;
ALTER TABLE org_club_role ADD COLUMN archived_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE org_club_role ADD COLUMN created_by UUID;
ALTER TABLE org_club_role DROP CONSTRAINT org_club_role_club_id_template_key_key;

CREATE UNIQUE INDEX org_club_role_active_template_uidx
    ON org_club_role (club_id, template_key)
    WHERE archived_at IS NULL AND template_key IS NOT NULL;

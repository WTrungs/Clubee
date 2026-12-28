ALTER TABLE org_club_role ADD COLUMN valid_from date;
ALTER TABLE org_club_role ADD COLUMN valid_until date;
ALTER TABLE org_club_role ADD CONSTRAINT ck_org_role_period CHECK (valid_from IS NULL OR valid_until IS NULL OR valid_from <= valid_until);

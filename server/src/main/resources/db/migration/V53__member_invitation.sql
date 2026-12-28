CREATE TABLE member_invitation (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	kind VARCHAR(10) NOT NULL,
	token VARCHAR(64) NOT NULL,
	email VARCHAR(254),
	created_by UUID NOT NULL,
	expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
	revoked_at TIMESTAMP WITH TIME ZONE,
	revoked_by UUID,
	use_count INTEGER NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT member_invitation_pk PRIMARY KEY (id),
	CONSTRAINT member_invitation_kind_ck CHECK (kind IN ('LINK', 'EMAIL')),
	CONSTRAINT member_invitation_email_ck CHECK ((kind = 'EMAIL') = (email IS NOT NULL) AND email = lower(email)),
	CONSTRAINT member_invitation_revoked_ck CHECK ((revoked_at IS NULL) = (revoked_by IS NULL)),
	CONSTRAINT member_invitation_use_ck CHECK (use_count >= 0 AND (kind = 'LINK' OR use_count <= 1))
);

CREATE UNIQUE INDEX member_invitation_token_ux ON member_invitation (token);
CREATE INDEX member_invitation_club_ix ON member_invitation (club_id, created_at DESC);

ALTER TABLE membership ADD COLUMN invitation_id UUID;

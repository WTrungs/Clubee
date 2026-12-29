CREATE TABLE audit_log (
	id UUID NOT NULL,
	seq BIGINT GENERATED ALWAYS AS IDENTITY,
	occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
	actor_id UUID NOT NULL,
	actor_name VARCHAR(200) NOT NULL,
	club_id UUID,
	action VARCHAR(60) NOT NULL,
	object_type VARCHAR(30) NOT NULL,
	object_id VARCHAR(100) NOT NULL,
	object_label TEXT NOT NULL,
	before_data JSON,
	after_data JSON,
	reason TEXT,
	names JSON NOT NULL,
	CONSTRAINT audit_log_pk PRIMARY KEY (id),
	CONSTRAINT audit_log_seq_ux UNIQUE (seq),
	CONSTRAINT audit_log_object_type_ck CHECK (object_type IN ('ACCOUNT', 'CLUB', 'POSITION', 'PERMISSION', 'ROLE',
		'PERMISSION_GROUP', 'MEMBERSHIP', 'TRANSACTION', 'ATTENDANCE', 'TERM', 'HANDOVER_ITEM', 'CONTRIBUTION'))
);

CREATE INDEX audit_log_club_ix ON audit_log (club_id, occurred_at DESC, seq DESC);

CREATE FUNCTION audit_log_append_only() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
	RAISE EXCEPTION 'audit_log chỉ ghi thêm, không sửa hay xóa';
END;
$$;

CREATE TRIGGER audit_log_append_only_tg BEFORE UPDATE OR DELETE ON audit_log
	FOR EACH ROW EXECUTE FUNCTION audit_log_append_only();

CREATE TRIGGER audit_log_no_truncate_tg BEFORE TRUNCATE ON audit_log
	FOR EACH STATEMENT EXECUTE FUNCTION audit_log_append_only();

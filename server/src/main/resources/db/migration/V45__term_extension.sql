CREATE TABLE term_extension (
	id UUID NOT NULL PRIMARY KEY,
	term_id UUID NOT NULL REFERENCES term(id),
	from_end_on DATE NOT NULL,
	to_end_on DATE NOT NULL,
	reason VARCHAR(500) NOT NULL,
	extended_by UUID NOT NULL,
	actor_name VARCHAR(255) NOT NULL,
	extended_at TIMESTAMP WITH TIME ZONE NOT NULL,
	moved_positions INTEGER NOT NULL,
	position_ids JSONB NOT NULL,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT term_extension_dates_ck CHECK (to_end_on > from_end_on AND to_end_on - from_end_on <= 365),
	CONSTRAINT term_extension_reason_ck CHECK (char_length(btrim(reason)) BETWEEN 1 AND 500),
	CONSTRAINT term_extension_positions_ck CHECK (moved_positions >= 0 AND jsonb_typeof(position_ids) = 'array'
		AND jsonb_array_length(position_ids) = moved_positions),
	CONSTRAINT term_extension_end_ux UNIQUE (term_id, to_end_on)
);

ALTER TABLE term_handover_item ADD COLUMN confirmation JSONB;
ALTER TABLE term_handover_item ADD COLUMN confirmation_revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE term_handover_item ADD CONSTRAINT term_handover_item_confirmation_ck
    CHECK ((status = 'CONFIRMED' AND confirmation IS NOT NULL AND jsonb_typeof(confirmation) = 'object')
        OR (status <> 'CONFIRMED' AND confirmation IS NULL));

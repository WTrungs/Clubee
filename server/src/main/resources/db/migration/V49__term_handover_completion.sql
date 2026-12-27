ALTER TABLE term_handover
    ADD COLUMN completed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN completed_by UUID,
    ADD COLUMN completed_by_name VARCHAR(255),
    ADD CONSTRAINT term_handover_completion_metadata CHECK (
        (status = 'OPEN' AND completed_at IS NULL AND completed_by IS NULL AND completed_by_name IS NULL)
        OR (status = 'COMPLETED' AND completed_at IS NOT NULL AND completed_by IS NOT NULL AND completed_by_name IS NOT NULL)
    );

ALTER TABLE position_assignment ADD COLUMN event_id UUID;
ALTER TABLE position_assignment ADD COLUMN assignment_snapshot TEXT;
CREATE INDEX position_assignment_event_ix ON position_assignment (club_id, event_id) WHERE event_id IS NOT NULL;

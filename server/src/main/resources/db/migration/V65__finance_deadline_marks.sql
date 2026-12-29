ALTER TABLE advance
	ADD COLUMN reminded_at TIMESTAMP WITH TIME ZONE,
	ADD COLUMN overdue_notified_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE dues_item
	ADD COLUMN reminded_soon_at TIMESTAMP WITH TIME ZONE,
	ADD COLUMN reminded_overdue_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX advance_settle_by_ix ON advance (settle_by) WHERE status IN ('DISBURSED', 'PARTIALLY_SETTLED');

CREATE INDEX dues_campaign_due_on_ix ON dues_campaign (due_on) WHERE status = 'OPEN';

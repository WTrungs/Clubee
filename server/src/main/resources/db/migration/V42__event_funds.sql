ALTER TABLE fin_transaction ALTER COLUMN description TYPE VARCHAR(500);

ALTER TABLE fin_transaction ALTER COLUMN search_text TYPE VARCHAR(1000);

INSERT INTO fund (id, club_id, kind, event_id, status, settled_at, created_at, updated_at, version)
SELECT gen_random_uuid(), event.club_id, 'EVENT', event.id,
	CASE WHEN event.status IN ('CLOSED', 'CANCELLED') THEN 'SETTLED' ELSE 'OPEN' END,
	CASE WHEN event.status IN ('CLOSED', 'CANCELLED') THEN event.updated_at END,
	CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0
FROM club_event event
WHERE (event.status IN ('APPROVED', 'REGISTRATION_OPEN', 'ONGOING', 'ENDED', 'CLOSED')
		OR (event.status = 'CANCELLED'
			AND event.status_before_cancel IN ('APPROVED', 'REGISTRATION_OPEN', 'ONGOING', 'ENDED')))
	AND NOT EXISTS (SELECT 1 FROM fund WHERE fund.event_id = event.id);

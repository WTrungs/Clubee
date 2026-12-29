UPDATE club_event
SET format = CASE WHEN location = '' THEN 'ONLINE' ELSE 'OFFLINE' END
WHERE format = 'HYBRID';

ALTER TABLE club_event DROP CONSTRAINT club_event_format_ck;

ALTER TABLE club_event ADD CONSTRAINT club_event_format_ck CHECK (format IN ('OFFLINE', 'ONLINE'));

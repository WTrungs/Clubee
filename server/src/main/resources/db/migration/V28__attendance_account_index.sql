CREATE INDEX session_attendance_record_account_ix ON session_attendance_record (account_id, club_id);

CREATE INDEX event_attendance_record_account_ix ON event_attendance_record (account_id, club_id, day_date);

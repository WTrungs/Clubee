CREATE INDEX absence_request_pending_ix ON absence_request (club_id, session_id) WHERE status = 'PENDING';

CREATE INDEX club_task_review_ix ON club_task (assigner_id) WHERE status = 'PENDING_REVIEW';

CREATE INDEX fin_transaction_pending_ix ON fin_transaction (club_id) WHERE status IN ('PROPOSED', 'APPROVED');

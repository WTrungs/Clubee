CREATE TABLE recruitment_interview_slot (
    id uuid PRIMARY KEY,
    club_id uuid NOT NULL,
    recruitment_id uuid NOT NULL,
    round_id uuid NOT NULL,
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    location varchar(200) NOT NULL,
    capacity integer NOT NULL,
    booked_count integer NOT NULL DEFAULT 0,
    judges text NOT NULL,
    created_by uuid NOT NULL,
    cancelled_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT recruitment_interview_slot_recruitment_fk FOREIGN KEY (club_id, recruitment_id) REFERENCES recruitment (club_id, id),
    CONSTRAINT recruitment_interview_slot_round_uq UNIQUE (recruitment_id, round_id, id),
    CONSTRAINT recruitment_interview_slot_time_ck CHECK (ends_at > starts_at AND ends_at <= starts_at + interval '8 hours'),
    CONSTRAINT recruitment_interview_slot_capacity_ck CHECK (capacity BETWEEN 1 AND 50),
    CONSTRAINT recruitment_interview_slot_seats_ck CHECK (booked_count BETWEEN 0 AND capacity),
    CONSTRAINT recruitment_interview_slot_cancelled_ck CHECK (cancelled_at IS NULL OR booked_count = 0)
);

CREATE TABLE recruitment_interview_booking (
    id uuid PRIMARY KEY,
    recruitment_id uuid NOT NULL,
    round_id uuid NOT NULL,
    slot_id uuid NOT NULL,
    application_id uuid NOT NULL,
    booked_at timestamptz NOT NULL,
    released_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT recruitment_interview_booking_slot_fk FOREIGN KEY (recruitment_id, round_id, slot_id)
        REFERENCES recruitment_interview_slot (recruitment_id, round_id, id),
    CONSTRAINT recruitment_interview_booking_application_fk FOREIGN KEY (recruitment_id, application_id)
        REFERENCES recruitment_application (recruitment_id, id)
);
CREATE UNIQUE INDEX recruitment_interview_booking_live_uq ON recruitment_interview_booking (application_id, round_id) WHERE released_at IS NULL;
CREATE INDEX recruitment_interview_booking_slot_ix ON recruitment_interview_booking (slot_id) WHERE released_at IS NULL;

CREATE FUNCTION recruitment_interview_count_seats() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP <> 'INSERT' AND OLD.released_at IS NULL THEN
        UPDATE recruitment_interview_slot SET booked_count = booked_count - 1 WHERE id = OLD.slot_id;
    END IF;
    IF TG_OP <> 'DELETE' AND NEW.released_at IS NULL THEN
        UPDATE recruitment_interview_slot SET booked_count = booked_count + 1 WHERE id = NEW.slot_id;
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER recruitment_interview_count_seats_tg AFTER INSERT OR UPDATE OR DELETE ON recruitment_interview_booking
    FOR EACH ROW EXECUTE FUNCTION recruitment_interview_count_seats();

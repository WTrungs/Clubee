package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.InterviewBooking;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface InterviewBookingRepository extends Repository<InterviewBooking, UUID> {
    InterviewBooking saveAndFlush(InterviewBooking booking);
    List<InterviewBooking> findBySlotIdInAndReleasedAtIsNull(Collection<UUID> slotIds);
    List<InterviewBooking> findByApplicationIdInAndReleasedAtIsNull(Collection<UUID> applicationIds);
}

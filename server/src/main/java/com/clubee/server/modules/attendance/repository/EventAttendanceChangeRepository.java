package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.EventAttendanceChange;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface EventAttendanceChangeRepository extends Repository<EventAttendanceChange, UUID> {

	EventAttendanceChange save(EventAttendanceChange change);

	List<EventAttendanceChange> findByRecordIdOrderByChangedAtDescIdDesc(UUID recordId);

	List<EventAttendanceChange> findByRecordIdInOrderByChangedAtDescIdDesc(Collection<UUID> recordIds);

}

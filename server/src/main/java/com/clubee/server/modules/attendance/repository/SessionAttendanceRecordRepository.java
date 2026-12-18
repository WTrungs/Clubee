package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface SessionAttendanceRecordRepository extends Repository<SessionAttendanceRecord, UUID> {

	SessionAttendanceRecord save(SessionAttendanceRecord record);

	Optional<SessionAttendanceRecord> findBySessionIdAndAccountId(UUID sessionId, UUID accountId);

}

package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.SessionAttendanceChange;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface SessionAttendanceChangeRepository extends Repository<SessionAttendanceChange, UUID> {

	SessionAttendanceChange save(SessionAttendanceChange change);

	List<SessionAttendanceChange> findByRecordIdInOrderByChangedAtAscIdAsc(Collection<UUID> recordIds);

}

package com.clubee.server.modules.mail.repository;

import com.clubee.server.modules.mail.entity.MailStatus;
import com.clubee.server.modules.mail.entity.OutboxMail;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.Repository;

public interface OutboxMailRepository extends Repository<OutboxMail, UUID> {

	OutboxMail save(OutboxMail mail);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
	Optional<OutboxMail> findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(MailStatus status, Instant now);

}

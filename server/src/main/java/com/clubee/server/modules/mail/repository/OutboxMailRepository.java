package com.clubee.server.modules.mail.repository;

import com.clubee.server.modules.mail.entity.MailStatus;
import com.clubee.server.modules.mail.entity.OutboxMail;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface OutboxMailRepository extends Repository<OutboxMail, UUID> {

	OutboxMail save(OutboxMail mail);

	List<OutboxMail> findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(MailStatus status, Instant now);

}

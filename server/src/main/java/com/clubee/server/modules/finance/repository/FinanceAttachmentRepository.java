package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.FinanceAttachment;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface FinanceAttachmentRepository extends Repository<FinanceAttachment, UUID> {

	FinanceAttachment saveAndFlush(FinanceAttachment attachment);

	List<FinanceAttachment> findByFileIdIn(Collection<UUID> fileIds);

	List<FinanceAttachment> findByTransactionIdIn(Collection<UUID> transactionIds);

	List<FinanceAttachment> findByAdvanceLineIdIn(Collection<UUID> advanceLineIds);

}

package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.DuesPayment;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DuesPaymentRepository extends Repository<DuesPayment, UUID> {

	DuesPayment saveAndFlush(DuesPayment payment);

	List<DuesPayment> findByItemIdIn(Collection<UUID> itemIds);

}

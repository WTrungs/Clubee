package com.clubee.server.modules.account.repository;

import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

public interface AccountRepository extends Repository<Account, UUID> {

	Account saveAndFlush(Account account);

	Optional<Account> findById(UUID id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Account> findForUpdateById(UUID id);

	List<Account> findByIdIn(Collection<UUID> ids);

	List<Account> findAll();

	Optional<Account> findByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCase(String email);

	boolean existsByStudentIdIgnoreCase(String studentId);

	boolean existsByStudentIdIgnoreCaseAndIdNot(String studentId, UUID id);

	boolean existsByIdAndStatus(UUID id, AccountStatus status);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Account> findForUpdateByEmailIgnoreCase(String email);

}

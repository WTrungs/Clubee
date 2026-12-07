package com.clubee.server.modules.account.repository;

import com.clubee.server.modules.account.entity.Account;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AccountRepository extends Repository<Account, UUID> {

	Account saveAndFlush(Account account);

	Optional<Account> findById(UUID id);

	List<Account> findByIdIn(Collection<UUID> ids);

	Optional<Account> findByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCase(String email);

}

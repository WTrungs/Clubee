package com.clubee.server.modules.account.repository;

import com.clubee.server.modules.account.entity.AccountToken;
import com.clubee.server.modules.account.entity.TokenPurpose;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AccountTokenRepository extends Repository<AccountToken, UUID> {

	AccountToken save(AccountToken token);

	Optional<AccountToken> findByTokenHash(String tokenHash);

	List<AccountToken> findByAccountIdAndPurposeAndUsedAtIsNullAndRevokedAtIsNull(UUID accountId, TokenPurpose purpose);

}

package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class GeneralFunds {

	private final FundRepository fundRepository;

	private final TransactionTemplate requiresNew;

	GeneralFunds(FundRepository fundRepository, PlatformTransactionManager transactionManager) {
		this.fundRepository = fundRepository;
		this.requiresNew = new TransactionTemplate(transactionManager);
		this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	Fund ensure(UUID clubId) {
		return fundRepository.findByClubIdAndKind(clubId, FundKind.GENERAL).orElseGet(() -> create(clubId));
	}

	private Fund create(UUID clubId) {
		try {
			requiresNew.executeWithoutResult(status -> fundRepository.saveAndFlush(Fund.general(clubId)));
		}
		catch (DataIntegrityViolationException ex) {
			return fundRepository.findByClubIdAndKind(clubId, FundKind.GENERAL).orElseThrow(() -> ex);
		}
		return fundRepository.findByClubIdAndKind(clubId, FundKind.GENERAL).orElseThrow();
	}

}

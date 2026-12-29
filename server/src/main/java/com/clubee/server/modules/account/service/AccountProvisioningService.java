package com.clubee.server.modules.account.service;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.account.api.NewAccount;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.account.school.StudentDetails;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountProvisioningService implements AccountProvisioning {

	private final AccountRepository accountRepository;

	private final PasswordEncoder passwordEncoder;

	AccountProvisioningService(AccountRepository accountRepository, PasswordEncoder passwordEncoder) {
		this.accountRepository = accountRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Override
	@Transactional
	public boolean createIfMissing(NewAccount newAccount) {
		String email = normalize(newAccount.email());
		StudentDetails student = studentOf(newAccount);
		Optional<Account> existing = accountRepository.findByEmailIgnoreCase(email);
		if (existing.isPresent()) {
			fillStudent(existing.get(), student);
			return false;
		}
		Account account = Account.register(email, newAccount.fullName().trim(),
			passwordEncoder.encode(newAccount.rawPassword()));
		switch (newAccount.kind()) {
			case ACTIVE_USER -> account.activate();
			case ADMIN -> {
				account.activate();
				account.grantAdmin();
			}
			case LOCKED_USER -> {
				account.activate();
				account.lock();
			}
			case UNVERIFIED_USER -> {
			}
		}
		if (newAccount.phone() != null || newAccount.birthDate() != null) {
			account.updateProfile(newAccount.fullName().trim(), newAccount.phone(), newAccount.birthDate());
		}
		if (available(student)) {
			account.updateStudent(student);
		}
		if (newAccount.lastLoginAt() != null) {
			account.recordLogin(newAccount.lastLoginAt());
		}
		accountRepository.saveAndFlush(account);
		return true;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UUID> findIdByEmail(String email) {
		return accountRepository.findByEmailIgnoreCase(normalize(email)).map(Account::getId);
	}

	private void fillStudent(Account account, StudentDetails student) {
		if (account.getStudentId() != null || !available(student)) {
			return;
		}
		account.updateStudent(student);
		accountRepository.saveAndFlush(account);
	}

	private boolean available(StudentDetails student) {
		return student != null && !accountRepository.existsByStudentIdIgnoreCase(student.studentId());
	}

	private static StudentDetails studentOf(NewAccount account) {
		StudentInfo info = account.studentInfo();
		if (info == null) {
			return null;
		}
		StudentDetails student = new StudentDetails(info.studentId(), info.facultyId(), info.className());
		if (!student.errors().isEmpty()) {
			throw new IllegalArgumentException("Invalid student details: " + student.errors().keySet());
		}
		return student;
	}

	private static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

}

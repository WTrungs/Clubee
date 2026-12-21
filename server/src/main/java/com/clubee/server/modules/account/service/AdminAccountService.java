package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.api.AdminClubProvider;
import com.clubee.server.modules.account.api.AdminClubView;
import com.clubee.server.modules.account.api.AdminMembership;
import com.clubee.server.modules.account.dto.AccountTransitionRequest;
import com.clubee.server.modules.account.dto.AdminAccountDetail;
import com.clubee.server.modules.account.dto.AdminAccountView;
import com.clubee.server.modules.account.dto.AdminLockEvent;
import com.clubee.server.modules.account.dto.AdminMetrics;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminAccountService {
	private final AccountRepository accounts;
	private final AdminClubProvider clubs;
	private final AccountTokenService tokens;
	private final PasswordService passwords;
	private final JdbcTemplate jdbc;
	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<AdminAccountView> list(CurrentUser user, String q, String status, String type, int page, int size) {
		requireAdmin(user);
		AccountStatus accountStatus = parse(AccountStatus.class, status);
		AccountType accountType = parse(AccountType.class, type);
		String query = normalize(q);
		List<AdminAccountView> result = accounts.findAll().stream()
			.filter(account -> accountStatus == null || account.getStatus() == accountStatus)
			.filter(account -> accountType == null || account.getAccountType() == accountType)
			.filter(account -> normalize(account.getFullName()).contains(query) || normalize(account.getEmail()).contains(query))
			.sorted(Comparator.comparing(Account::getCreatedAt).reversed().thenComparing(Account::getId))
			.map(this::view).toList();
		return page(result, page, size);
	}

	@Transactional
	public AdminAccountDetail detail(CurrentUser user, UUID id) {
		requireAdmin(user);
		Account account = find(id);
		List<AdminMembership> memberships = clubs.membershipsOf(id).stream()
			.filter(membership -> !"PENDING".equals(membership.status())).toList();
		event(user.id(), id, "VIEW_ACCOUNT", null);
		return new AdminAccountDetail(view(account), tokens.pendingEmail(id).orElse(null), account.getPhone(),
			account.getBirthDate(), account.getAvatarUrl(), null, memberships, history(id));
	}

	@Transactional
	public AdminAccountView transition(CurrentUser user, UUID id, AccountTransitionRequest request) {
		requireAdmin(user);
		Account account = accounts.findForUpdateById(id).orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));
		if (request.version() == null || request.version() != account.getVersion()) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT);
		}
		if (id.equals(user.id())) throw new BusinessException(ErrorCode.SELF_LOCK);
		if (account.getAccountType() == AccountType.ADMIN) throw new BusinessException(ErrorCode.ADMIN_TARGET);
		String action = request.action();
		if (!("LOCK".equals(action) && account.getStatus() == AccountStatus.ACTIVE)
				&& !("UNLOCK".equals(action) && account.getStatus() == AccountStatus.LOCKED)) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION);
		}
		String reason = request.reason() == null ? "" : request.reason().trim();
		if (reason.length() < 5 || reason.length() > 500) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("reason", "error.admin.reason.invalid");
		}
		if ("LOCK".equals(action)) account.lock(); else account.unlock();
		accounts.saveAndFlush(account);
		event(user.id(), id, action, reason);
		return view(account);
	}

	@Transactional
	public void resetPassword(CurrentUser user, UUID id) {
		requireAdmin(user);
		Account account = accounts.findForUpdateById(id).orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));
		if (account.getStatus() == AccountStatus.LOCKED) throw new BusinessException(ErrorCode.ACCOUNT_LOCKED)
			.withStatus(org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT);
		if (account.getStatus() != AccountStatus.ACTIVE) throw new BusinessException(ErrorCode.INVALID_TRANSITION);
		passwords.requestResetForAdmin(account);
		event(user.id(), id, "SEND_PASSWORD_RESET", null);
	}

	@Transactional(readOnly = true)
	public AdminMetrics metrics(CurrentUser user) {
		requireAdmin(user);
		List<Account> all = accounts.findAll().stream().filter(a -> a.getAccountType() == AccountType.USER).toList();
		Map<String, Long> counts = new LinkedHashMap<>();
		for (AccountStatus status : AccountStatus.values()) {
			counts.put(status.name(), all.stream().filter(a -> a.getStatus() == status).count());
		}
		Instant now = clock.instant();
		Instant start = jdbc.queryForObject("SELECT started_at FROM system_error_observation_start WHERE id = 1",
			(rs, row) -> rs.getTimestamp(1).toInstant());
		Long errors = start != null && !start.isAfter(now.minus(Duration.ofHours(24)))
			? jdbc.queryForObject("SELECT count(*) FROM system_error_observation WHERE observed_at >= ? AND observed_at <= ?",
				Long.class, java.sql.Timestamp.from(now.minus(Duration.ofHours(24))), java.sql.Timestamp.from(now)) : null;
		long active = all.stream().filter(a -> a.getLastLoginAt() != null
			&& !a.getLastLoginAt().isBefore(now.minus(Duration.ofDays(30)))).count();
		return new AdminMetrics(clubs.list().size(), counts, active, errors, start, now);
	}

	@Transactional(readOnly = true)
	public PageResponse<AdminClubView> clubs(CurrentUser user, String q, String status, int page, int size) {
		requireAdmin(user);
		if (status != null && !status.isBlank() && !List.of("ACTIVE", "SUSPENDED", "DISSOLVED").contains(status)) {
			throw new BusinessException(ErrorCode.VALIDATION);
		}
		String query = normalize(q);
		return page(clubs.list().stream().filter(club -> status == null || status.isBlank() || club.status().equals(status))
			.filter(club -> normalize(club.name()).contains(query) || normalize(club.shortName()).contains(query))
			.sorted(Comparator.comparing(AdminClubView::name).thenComparing(AdminClubView::id)).toList(), page, size);
	}

	private AdminAccountView view(Account account) {
		List<AdminLockEvent> events = history(account.getId());
		AdminLockEvent last = events.isEmpty() ? null : events.getFirst();
		boolean locked = account.getStatus() == AccountStatus.LOCKED;
		List<String> actions = account.getAccountType() == AccountType.ADMIN
			? (account.getStatus() == AccountStatus.ACTIVE ? List.of("SEND_PASSWORD_RESET") : List.of())
			: switch (account.getStatus()) {
				case ACTIVE -> List.of("LOCK", "SEND_PASSWORD_RESET");
				case LOCKED -> List.of("UNLOCK");
				case PENDING_VERIFICATION -> List.of();
			};
		int clubCount = (int) clubs.membershipsOf(account.getId()).stream()
			.filter(m -> List.of("ACTIVE", "PROBATION", "ON_LEAVE").contains(m.status()))
			.map(AdminMembership::clubId).distinct().count();
		return new AdminAccountView(account.getId(), account.getFullName(), account.getEmail(), account.getStatus(),
			account.getAccountType(), account.getCreatedAt(), account.getLastLoginAt(), clubCount,
			locked && last != null ? last.reason() : null, locked && last != null ? last.at() : null, actions, account.getVersion());
	}

	private List<AdminLockEvent> history(UUID id) {
		return jdbc.query("""
			SELECT e.action, e.created_at, e.reason, a.id, a.full_name, a.avatar_url
			FROM account_admin_event e LEFT JOIN account a ON a.id = e.actor_id
			WHERE e.target_id = ? AND e.action IN ('LOCK', 'UNLOCK') ORDER BY e.created_at DESC, e.id DESC
			""", (rs, row) -> new AdminLockEvent(rs.getString(1), rs.getTimestamp(2).toInstant(),
				rs.getObject(4, UUID.class) == null ? null : new AdminLockEvent.Person(rs.getObject(4, UUID.class),
					rs.getString(5), rs.getString(6)), rs.getString(3)), id);
	}

	private void event(UUID actor, UUID target, String action, String reason) {
		String before = "LOCK".equals(action) ? "ACTIVE" : "UNLOCK".equals(action) ? "LOCKED" : null;
		String after = "LOCK".equals(action) ? "LOCKED" : "UNLOCK".equals(action) ? "ACTIVE" : null;
		jdbc.update("INSERT INTO account_admin_event (id, actor_id, target_id, action, reason, before_status, after_status) VALUES (?, ?, ?, ?, ?, ?, ?)",
			UUID.randomUUID(), actor, target, action, reason, before, after);
	}

	private Account find(UUID id) {
		return accounts.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));
	}

	private void requireAdmin(CurrentUser user) {
		if (user == null || !"ADMIN".equals(user.accountType())) throw new BusinessException(ErrorCode.ADMIN_ONLY);
	}

	private static <E extends Enum<E>> E parse(Class<E> type, String value) {
		if (value == null || value.isBlank()) return null;
		try { return Enum.valueOf(type, value); }
		catch (IllegalArgumentException ex) { throw new BusinessException(ErrorCode.VALIDATION); }
	}

	private static String normalize(String value) {
		return Normalizer.normalize(value == null ? "" : value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
			.replaceAll("\\p{M}+", "").replace('đ', 'd');
	}

	private static <T> PageResponse<T> page(List<T> items, int page, int size) {
		if (page < 0 || size < 1 || size > 100) throw new BusinessException(ErrorCode.VALIDATION);
		int from = (int) Math.min((long) page * size, items.size());
		int to = Math.min(from + size, items.size());
		return new PageResponse<>(items.subList(from, to), page, size, items.size(), (items.size() + size - 1) / size);
	}
}

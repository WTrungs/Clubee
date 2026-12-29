package com.clubee.server.modules.notification.api;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class SentNotices implements Notifier {

	private final List<Sent> sent = new ArrayList<>();

	@Override
	public void notify(Collection<UUID> recipients, Notice notice) {
		List<UUID> reached = recipients.stream()
			.filter(Objects::nonNull)
			.filter(id -> !id.equals(notice.actorId()))
			.distinct()
			.toList();
		if (!reached.isEmpty()) {
			sent.add(new Sent(reached, notice));
		}
	}

	public List<Sent> all() {
		return List.copyOf(sent);
	}

	public Sent only() {
		if (sent.size() != 1) {
			throw new AssertionError("Expected one notice but got " + sent);
		}
		return sent.getFirst();
	}

	public List<String> titlesFor(UUID accountId) {
		return sent.stream()
			.filter(item -> item.recipients().contains(accountId))
			.map(item -> item.notice().title())
			.toList();
	}

	public record Sent(List<UUID> recipients, Notice notice) {

		public String title() {
			return notice.title();
		}

		public String body() {
			return notice.body();
		}

	}

}

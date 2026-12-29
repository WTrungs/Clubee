package com.clubee.server.modules.event.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "event_subcommittee")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventSubcommittee extends BaseEntity {

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "name", nullable = false, length = 120)
	private String name;

	@Column(name = "description", nullable = false, length = 1000)
	private String description;

	@Column(name = "quota")
	private Integer quota;

	@Column(name = "lead_account_id")
	private UUID leadAccountId;

	public static EventSubcommittee create(UUID eventId, UUID clubId, String name, String description, Integer quota) {
		EventSubcommittee sub = new EventSubcommittee();
		sub.eventId = eventId;
		sub.clubId = clubId;
		sub.name = name;
		sub.description = description;
		sub.quota = quota;
		return sub;
	}

	public void assignLead(UUID leadAccountId) {
		this.leadAccountId = leadAccountId;
	}

	public void clearLead() {
		this.leadAccountId = null;
	}

}

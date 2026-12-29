package com.clubee.server.modules.club.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "club")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Club extends BaseEntity {

	@Column(nullable = false, length = 100)
	private String name;

	@Column(name = "short_name", nullable = false, length = 10)
	private String shortName;

	@Column(nullable = false, length = 50)
	private String field;

	@Column(nullable = false, length = 1000)
	private String description;

	@Column(name = "founded_on", nullable = false, updatable = false)
	private LocalDate foundedOn;

	@Column(name = "contact_email", length = 254)
	private String contactEmail;

	@Column(name = "contact_phone", length = 11)
	private String contactPhone;

	@Column(name = "contact_url", length = 200)
	private String contactUrl;

	@Column(nullable = false, length = 5000)
	private String rules;

	@Column(name = "collects_student_id", nullable = false)
	private boolean collectsStudentId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ClubStatus status;

	@Column(name = "search_name", nullable = false)
	private String searchName;

	@Column(name = "search_directory", nullable = false)
	private String searchDirectory;

	@Column(name = "logo_file_id")
	private UUID logoFileId;

	@Column(name = "cover_file_id")
	private UUID coverFileId;

	public static Club found(String name, String shortName, String field, String description, LocalDate foundedOn) {
		Club club = new Club();
		club.foundedOn = foundedOn;
		club.rules = "";
		club.status = ClubStatus.ACTIVE;
		club.describe(name, shortName, field, description);
		return club;
	}

	public void updateProfile(String name, String shortName, String field, String description, String contactEmail,
		String contactPhone, String contactUrl, String rules, boolean collectsStudentId) {
		describe(name, shortName, field, description);
		this.contactEmail = contactEmail;
		this.contactPhone = contactPhone;
		this.contactUrl = contactUrl;
		this.rules = rules;
		this.collectsStudentId = collectsStudentId;
	}

	public void changeStatus(ClubStatus target) {
		status = target;
	}

	public void changeLogo(UUID fileId) {
		logoFileId = fileId;
	}

	public void changeCover(UUID fileId) {
		coverFileId = fileId;
	}

	public boolean isActive() {
		return status == ClubStatus.ACTIVE;
	}

	public boolean isDissolved() {
		return status == ClubStatus.DISSOLVED;
	}

	private void describe(String name, String shortName, String field, String description) {
		this.name = name;
		this.shortName = shortName;
		this.field = field;
		this.description = description;
		this.searchName = SearchText.normalize(name + " " + shortName);
		this.searchDirectory = SearchText.normalize(name + " " + shortName + " " + field);
	}

}

package com.clubee.server.modules.account.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.account.school.SchoolCatalog;
import com.clubee.server.modules.account.school.StudentDetails;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "account")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account extends BaseEntity {

	@Column(nullable = false, length = 254)
	private String email;

	@Column(name = "full_name", nullable = false, length = 100)
	private String fullName;

	@Column(name = "password_hash", nullable = false, length = 100)
	private String passwordHash;

	@Column(name = "avatar_url", length = 500)
	private String avatarUrl;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private AccountStatus status;

	@Enumerated(EnumType.STRING)
	@Column(name = "account_type", nullable = false, length = 20)
	private AccountType accountType;

	@Column(name = "last_login_at")
	private Instant lastLoginAt;

	@Column(length = 10)
	private String phone;

	@Column(name = "birth_date")
	private LocalDate birthDate;

	@Column(name = "profile_version", nullable = false)
	private long profileVersion;

	@Column(name = "student_id", length = 20)
	private String studentId;

	@Column(name = "faculty_id", length = 20)
	private String facultyId;

	@Column(name = "class_name", length = 30)
	private String className;

	public static Account register(String email, String fullName, String passwordHash) {
		Account account = new Account();
		account.email = email;
		account.fullName = fullName;
		account.passwordHash = passwordHash;
		account.status = AccountStatus.PENDING_VERIFICATION;
		account.accountType = AccountType.USER;
		return account;
	}

	public void activate() {
		if (status == AccountStatus.PENDING_VERIFICATION) {
			status = AccountStatus.ACTIVE;
		}
	}

	public void lock() {
		if (status == AccountStatus.ACTIVE) {
			status = AccountStatus.LOCKED;
		}
	}

	public void unlock() {
		if (status == AccountStatus.LOCKED) {
			status = AccountStatus.ACTIVE;
		}
	}

	public void updateProfile(String newFullName, String newPhone, LocalDate newBirthDate) {
		fullName = newFullName;
		phone = newPhone;
		birthDate = newBirthDate;
		touchProfile();
	}

	public void updateStudent(StudentDetails student) {
		studentId = student.studentId();
		facultyId = student.facultyId();
		className = student.className();
	}

	public StudentInfo studentInfo() {
		return SchoolCatalog.findFaculty(facultyId)
			.map(faculty -> new StudentInfo(studentId, faculty.id(), faculty.name(), className))
			.orElse(null);
	}

	public void changeEmail(String newEmail) {
		email = newEmail;
		touchProfile();
	}

	public void changeAvatar(String newAvatarUrl) {
		avatarUrl = newAvatarUrl;
		touchProfile();
	}

	public void touchProfile() {
		profileVersion++;
	}

	public void changePassword(String newPasswordHash) {
		passwordHash = newPasswordHash;
	}

	public void grantAdmin() {
		accountType = AccountType.ADMIN;
	}

	public void recordLogin(Instant at) {
		lastLoginAt = at;
	}


}

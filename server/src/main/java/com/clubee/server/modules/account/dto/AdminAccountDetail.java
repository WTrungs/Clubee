package com.clubee.server.modules.account.dto;

import com.clubee.server.modules.account.api.StudentInfo;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.time.LocalDate;
import java.util.List;

public record AdminAccountDetail(@JsonUnwrapped AdminAccountView account, String pendingEmail, String phone,
		LocalDate birthDate, String avatarUrl, StudentInfo studentInfo, List<AdminLockEvent> lockHistory) {
}

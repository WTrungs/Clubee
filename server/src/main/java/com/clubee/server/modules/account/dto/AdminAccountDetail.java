package com.clubee.server.modules.account.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.time.LocalDate;
import java.util.List;

public record AdminAccountDetail(@JsonUnwrapped AdminAccountView account, String pendingEmail, String phone,
		LocalDate birthDate, String avatarUrl, Object studentInfo, List<AdminLockEvent> lockHistory) {
}

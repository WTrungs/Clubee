package com.clubee.server.modules.member.api;

import java.time.LocalDate;

public record MemberInfo(String displayTitle, String internalNote, LocalDate joinedOn) {
}

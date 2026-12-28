package com.clubee.server.modules.member.api;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;

public record MemberInfoEntry(Instant at, PersonName actor, MemberInfoField field, String from, String to) {
}

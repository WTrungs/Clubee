package com.clubee.server.modules.member.api;

public record MembershipCounts(long probation, long active, long onLeave, long joined, long left) {
}

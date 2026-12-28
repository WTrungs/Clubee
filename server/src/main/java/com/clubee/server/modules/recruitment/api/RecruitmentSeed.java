package com.clubee.server.modules.recruitment.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RecruitmentSeed(UUID clubId, UUID createdBy, Instant createdAt, String name, String description, Instant opensAt, Instant closesAt,
        List<Quota> quotas, List<String> rounds, List<Question> questions, List<Criterion> criteria, List<UUID> judges, List<Slot> slots,
        List<Application> applications, Result result) {
    public enum Decision {
        ADMITTED, DECLINED, RESERVE, NOT_ADMITTED
    }

    public record Quota(UUID departmentId, int quota) {
    }

    public record Question(String text, boolean required) {
    }

    public record Criterion(String name, int maxScore) {
    }

    public record Slot(int round, Instant startsAt, Instant endsAt, String location, int capacity, List<UUID> judges) {
    }

    public record Application(UUID accountId, List<UUID> choices, List<String> answers, Instant submittedAt, List<Review> reviews, Booking booking,
            List<Card> cards, Outcome outcome) {
        @Override
        public String toString() {
            return "Application[]";
        }
    }

    public record Review(Integer score, String note, Instant at) {
        @Override
        public String toString() {
            return "Review[]";
        }
    }

    public record Booking(int slot, Instant at) {
    }

    public record Card(UUID judgeId, int round, String relationNote, List<Integer> scores, String comment, Instant at) {
        @Override
        public String toString() {
            return "Card[]";
        }
    }

    public record Outcome(Decision decision, UUID departmentId, Integer reserveOrder) {
    }

    public record Result(Instant finalizedAt, int responseDays, Instant closedAt, String closeReason) {
    }
}

package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.recruitment.dto.InterviewSlotRequest;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

record InterviewForm(Instant startsAt, Instant endsAt, String location, Integer capacity, List<UUID> judgeIds, List<FieldErrorDetail> errors) {
    static final int CAPACITY_MIN = 1;
    static final int CAPACITY_MAX = 50;
    static final int LOCATION_MIN = 2;
    static final int LOCATION_MAX = 200;
    static final int MAX_HOURS = 8;
    private static final int YEAR_MIN = 2000;
    private static final int YEAR_MAX = 9999;

    static InterviewForm parse(InterviewSlotRequest request, Instant currentStart, Set<UUID> allowedJudges, Instant now) {
        var errors = new ArrayList<FieldErrorDetail>();
        var startsAt = instant(request.startsAt()).orElse(null);
        var endsAt = instant(request.endsAt()).orElse(null);
        if (startsAt == null) errors.add(new FieldErrorDetail("startsAt", "Giờ bắt đầu không hợp lệ."));
        else if (!startsAt.equals(currentStart) && !startsAt.isAfter(now)) {
            errors.add(new FieldErrorDetail("startsAt", "Giờ bắt đầu phải sau thời điểm hiện tại."));
        }
        if (endsAt == null) errors.add(new FieldErrorDetail("endsAt", "Giờ kết thúc không hợp lệ."));
        else if (startsAt != null && !endsAt.isAfter(startsAt)) errors.add(new FieldErrorDetail("endsAt", "Giờ kết thúc phải sau giờ bắt đầu."));
        else if (startsAt != null && Duration.between(startsAt, endsAt).compareTo(Duration.ofHours(MAX_HOURS)) > 0) {
            errors.add(new FieldErrorDetail("endsAt", "Một ca dài tối đa " + MAX_HOURS + " giờ."));
        }
        var location = request.location() == null ? "" : request.location().strip();
        if (!TextLength.within(location, LOCATION_MIN, LOCATION_MAX)) {
            errors.add(new FieldErrorDetail("location", "Nơi phỏng vấn cần từ " + LOCATION_MIN + " đến " + LOCATION_MAX + " ký tự."));
        }
        var capacity = WholeNumbers.within(request.capacity(), CAPACITY_MIN, CAPACITY_MAX);
        if (capacity.isEmpty()) errors.add(new FieldErrorDetail("capacity", "Sức chứa là số nguyên từ " + CAPACITY_MIN + " đến " + CAPACITY_MAX + "."));
        var sent = request.judgeIds() == null ? List.<String>of() : request.judgeIds().stream().filter(Objects::nonNull).distinct().toList();
        var judges = sent.stream().map(QueryParams::uuid).flatMap(Optional::stream).distinct().toList();
        if (judges.size() != sent.size() || !allowedJudges.containsAll(judges)) {
            errors.add(new FieldErrorDetail("judgeIds", "Chỉ chọn giám khảo của đợt tuyển."));
        }
        return new InterviewForm(startsAt, endsAt, location, capacity.isPresent() ? capacity.getAsInt() : null, judges, List.copyOf(errors));
    }

    private static Optional<Instant> instant(String value) {
        if (value == null || value.isBlank()) return Optional.empty();
        try {
            return Optional.of(OffsetDateTime.parse(value.strip())).filter(moment -> moment.getYear() >= YEAR_MIN && moment.getYear() <= YEAR_MAX)
                .map(OffsetDateTime::toInstant);
        } catch (DateTimeParseException error) {
            return Optional.empty();
        }
    }
}

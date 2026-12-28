package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubDirectoryQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.*;
import com.clubee.server.modules.recruitment.dto.*;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class RecruitmentService {
    private final RecruitmentRepository recruitments;
    private final RecruitmentJudgeRepository judges;
    private final MembershipQuery memberships;
    private final ClubPermissionQuery permissions;
    private final ScopedPermissionQuery scoped;
    private final DepartmentQuery departments;
    private final AccountDirectory accounts;
    private final ClubMutationLock locks;
    private final RecruitmentPositionRecorder positions;
    private final AuditLog audit;
    private final JsonMapper json;
    private final Validator validator;
    private final ClubQuery clubs;
    private final ClubDirectoryQuery clubDirectory;
    private final Clock clock;

    public record JudgeCandidate(UUID id, String fullName, String departmentName) {
    }

    @Transactional(readOnly = true)
    public PageResponse<RecruitmentSummary> list(UUID clubId, UUID actorId, int page, int size) {
        member(clubId, actorId);
        if (page < 0 || size < 1 || size > 100) throw new BusinessException(ErrorCode.VALIDATION);
        var rows = recruitments.findByClubIdOrderByOpensAtDesc(clubId).stream()
            .sorted(Comparator.comparing((Recruitment row) -> row.getClosedAt() != null))
            .filter(row -> canView(row, actorId)).map(row -> {
            var config = configuration(row);
            return new RecruitmentSummary(row.getId(), row.getName(), row.getOpensAt(), row.getClosesAt(), status(row),
                config.quotas().stream().mapToInt(RecruitmentRequest.Quota::quota).sum(), config.rounds().size(), null, null);
        }).toList();
        if (rows.isEmpty() && !has(clubId, actorId, "REC-01")) throw new BusinessException(ErrorCode.FORBIDDEN);
        int from = (int) Math.min((long) page * size, rows.size());
        return new PageResponse<>(rows.subList(from, Math.min(from + size, rows.size())), page, size, rows.size(), (rows.size() + size - 1) / size);
    }

    @Transactional(readOnly = true)
    public RecruitmentResponse get(UUID clubId, UUID actorId, UUID recruitmentId) {
        member(clubId, actorId);
        var row = find(clubId, recruitmentId);
        if (!canView(row, actorId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        return response(row, actorId);
    }

    @Transactional
    public RecruitmentResponse create(UUID clubId, UUID actorId, RecruitmentRequest request) {
        locks.acquire(clubId);
        writableClub(clubId);
        require(clubId, actorId, "REC-02");
        if (clubDirectory.findActiveClub(clubId).isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.recruitment.clubSuspended");
        }
        if (request.name() == null || request.description() == null || request.opensAt() == null || request.closesAt() == null
                || request.quotas() == null || request.rounds() == null || request.questions() == null || request.judgeIds() == null) invalid("name");
        validate(request);
        if (!request.opensAt().isAfter(Instant.now(clock))) invalid("opensAt");
        if (!request.closesAt().isAfter(request.opensAt())) invalid("closesAt");
        var config = normalize(null, request);
        var row = recruitments.saveAndFlush(Recruitment.create(clubId, actorId, request.name(), request.description(), request.opensAt(), request.closesAt(), json.writeValueAsString(config)));
        validateDepartments(clubId, config);
        syncJudges(row, actorId, request.judgeIds());
        record(row, actorId, "CREATE_RECRUITMENT", null, null);
        return response(row, actorId);
    }

    @Transactional
    public RecruitmentResponse update(UUID clubId, UUID actorId, UUID recruitmentId, RecruitmentRequest request) {
        locks.acquire(clubId);
        writableClub(clubId);
        member(clubId, actorId);
        boolean judgesOnly = request.name() == null && request.description() == null && request.opensAt() == null && request.closesAt() == null
            && request.quotas() == null && request.rounds() == null && request.questions() == null && request.criteria() == null && request.judgeIds() != null;
        require(clubId, actorId, judgesOnly ? "REC-06" : "REC-03");
        var row = find(clubId, recruitmentId);
        version(request.version(), row.getVersion());
        if (row.getClosedAt() != null) throw new BusinessException(ErrorCode.RECRUITMENT_FINALIZED);
        validate(request);
        var old = configuration(row);
        boolean started = !Instant.now(clock).isBefore(row.getOpensAt());
        if (started && (request.opensAt() != null && !request.opensAt().equals(row.getOpensAt())
                || request.rounds() != null && !request.rounds().equals(old.rounds())
                || request.questions() != null && !request.questions().equals(old.questions()))) {
            throw new BusinessException(ErrorCode.RECRUITMENT_STARTED);
        }
        var opens = request.opensAt() == null ? row.getOpensAt() : request.opensAt();
        var closes = request.closesAt() == null ? row.getClosesAt() : request.closesAt();
        if (!closes.isAfter(opens) || started && closes.isBefore(row.getClosesAt())) invalid("closesAt");
        if (!started && !opens.isAfter(Instant.now(clock))) invalid("opensAt");
        String before = json.writeValueAsString(response(row, actorId));
        var config = normalize(old, request);
        if (request.quotas() != null) validateDepartments(clubId, config);
        boolean assignmentsChanged = request.judgeIds() != null && syncJudges(row, actorId, request.judgeIds());
        boolean contentChanged = row.change(request.name() == null ? row.getName() : request.name(), request.description() == null ? row.getDescription() : request.description(), opens, closes, json.writeValueAsString(config));
        if (!contentChanged && !assignmentsChanged) return response(row, actorId);
        if (assignmentsChanged) row.changeAssignments();
        recruitments.saveAndFlush(row);
        record(row, actorId, "UPDATE_RECRUITMENT", before, null);
        return response(row, actorId);
    }

    @Transactional
    public RecruitmentResponse earlyClose(UUID clubId, UUID actorId, UUID recruitmentId, EarlyClosureRequest request) {
        locks.acquire(clubId);
        writableClub(clubId);
        require(clubId, actorId, "REC-03");
        var row = find(clubId, recruitmentId);
        version(request.version(), row.getVersion());
        if (row.getClosedAt() != null) throw new BusinessException(ErrorCode.INVALID_TRANSITION);
        if (!validator.validate(request).isEmpty()) invalid("reason");
        throw new BusinessException(ErrorCode.RECRUITMENT_APPLICATIONS_UNAVAILABLE);
    }

    @Transactional(readOnly = true)
    public List<JudgeCandidate> candidates(UUID clubId, UUID actorId, String q) {
        require(clubId, actorId, "REC-06");
        var members = memberships.findActiveByClub(clubId);
        var names = accounts.namesOf(members.stream().map(member -> member.accountId()).toList());
        String search = q == null ? "" : q.strip().toLowerCase(Locale.ROOT);
        return members.stream().map(member -> {
            var name = names.get(member.accountId());
            String department = member.mainDepartmentId() == null ? null : departments.find(clubId, member.mainDepartmentId()).map(DepartmentView::name).orElse(null);
            return new JudgeCandidate(member.accountId(), name == null ? "Không xác định" : name.fullName(), department);
        }).filter(person -> person.fullName().toLowerCase(Locale.ROOT).contains(search)).toList();
    }

    private boolean syncJudges(Recruitment row, UUID actorId, List<UUID> requested) {
        var current = activeJudges(row);
        var old = current.stream().map(RecruitmentJudge::getAccountId).collect(java.util.stream.Collectors.toSet());
        var next = new HashSet<>(requested);
        if (old.equals(next)) return false;
        require(row.getClubId(), actorId, "REC-06");
        for (var id : next) {
            if (!old.contains(id) && memberships.findCurrent(row.getClubId(), id).map(member -> member.status() != MemberStatus.ACTIVE).orElse(true)) invalid("judgeIds");
        }
        for (var judge : current) {
            if (next.contains(judge.getAccountId())) continue;
            positions.revoke(row.getClubId(), actorId, judge.getAccountId(), row.getId(), "Gỡ phân công Giám khảo");
            judge.finish(Instant.now(clock));
            judges.saveAndFlush(judge);
        }
        for (var id : next) {
            if (old.contains(id)) continue;
            judges.saveAndFlush(RecruitmentJudge.assign(row.getClubId(), row.getId(), id, actorId));
            positions.grant(row.getClubId(), actorId, id, row.getId());
        }
        return true;
    }

    private RecruitmentConfiguration normalize(RecruitmentConfiguration old, RecruitmentRequest request) {
        var quotas = request.quotas() == null ? old.quotas() : request.quotas();
        var rounds = request.rounds() == null ? old.rounds() : request.rounds().stream().map(round -> new RecruitmentRequest.Round(ownedId(round.id(), old == null ? List.of() : old.rounds().stream().map(RecruitmentRequest.Round::id).toList(), "rounds"), round.name())).toList();
        var questions = request.questions() == null ? old.questions() : request.questions().stream().map(question -> new RecruitmentRequest.Question(ownedId(question.id(), old == null ? List.of() : old.questions().stream().map(RecruitmentRequest.Question::id).toList(), "questions"), question.text(), question.required())).toList();
        var criteria = request.criteria() == null ? (old == null ? List.<RecruitmentRequest.Criterion>of() : old.criteria()) : request.criteria().stream().map(criterion -> new RecruitmentRequest.Criterion(ownedId(criterion.id(), old == null ? List.of() : old.criteria().stream().map(RecruitmentRequest.Criterion::id).toList(), "criteria"), criterion.name(), criterion.maxScore())).toList();
        if (quotas.stream().map(RecruitmentRequest.Quota::departmentId).distinct().count() != quotas.size()) invalid("quotas");
        if (rounds.stream().map(RecruitmentRequest.Round::id).distinct().count() != rounds.size()
                || rounds.stream().map(round -> round.name().toLowerCase(Locale.ROOT)).distinct().count() != rounds.size()) invalid("rounds");
        if (questions.stream().map(RecruitmentRequest.Question::id).distinct().count() != questions.size()) invalid("questions");
        if (criteria.stream().map(RecruitmentRequest.Criterion::id).distinct().count() != criteria.size()
                || criteria.stream().map(criterion -> criterion.name().toLowerCase(Locale.ROOT)).distinct().count() != criteria.size()) invalid("criteria");
        return new RecruitmentConfiguration(quotas, rounds, questions, criteria);
    }

    private UUID ownedId(UUID id, List<UUID> existing, String field) {
        if (id == null) return UUID.randomUUID();
        if (!existing.contains(id)) invalid(field);
        return id;
    }

    private void validateDepartments(UUID clubId, RecruitmentConfiguration config) {
        var active = departments.findActive(clubId).stream().map(DepartmentView::id).collect(java.util.stream.Collectors.toSet());
        if (config.quotas().stream().anyMatch(quota -> !active.contains(quota.departmentId()))) invalid("quotas");
    }

    private void validate(RecruitmentRequest request) {
        if (!validator.validate(request).isEmpty()) throw new jakarta.validation.ConstraintViolationException(validator.validate(request));
        if (request.judgeIds() != null && new HashSet<>(request.judgeIds()).size() != request.judgeIds().size()) invalid("judgeIds");
    }

    private RecruitmentResponse response(Recruitment row, UUID actorId) {
        var config = configuration(row);
        var people = activeJudges(row).stream().map(RecruitmentJudge::getAccountId).toList();
        var names = accounts.namesOf(people);
        var actions = new ArrayList<String>();
        if (row.getClosedAt() == null && clubs.find(row.getClubId()).filter(club -> !club.dissolved()).isPresent()) {
            if (has(row.getClubId(), actorId, "REC-03")) actions.add("EDIT");
            if (has(row.getClubId(), actorId, "REC-06")) actions.add("ASSIGN_JUDGES");
        }
        return new RecruitmentResponse(row.getId(), row.getName(), row.getOpensAt(), row.getClosesAt(), status(row),
            config.quotas().stream().mapToInt(RecruitmentRequest.Quota::quota).sum(), config.rounds().size(), null, null, row.getDescription(),
            config.quotas().stream().map(quota -> new RecruitmentResponse.Quota(quota.departmentId(), departments.find(row.getClubId(), quota.departmentId()).map(DepartmentView::name).orElse("Ban đã đóng"), quota.quota())).toList(),
            config.rounds(), config.questions(), people.stream().map(id -> names.getOrDefault(id, new PersonName(id, "Không xác định"))).toList(), config.criteria(), false,
            accounts.namesOf(List.of(row.getCreatedBy())).getOrDefault(row.getCreatedBy(), new PersonName(row.getCreatedBy(), "Không xác định")),
            row.getCreatedAt(), !Instant.now(clock).isBefore(row.getOpensAt()), List.of(), null, null, List.of(), row.getClosedAt(), List.copyOf(actions), row.getVersion());
    }

    private Recruitment find(UUID clubId, UUID id) {
        return recruitments.findByClubIdAndId(clubId, id).orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }
    private RecruitmentConfiguration configuration(Recruitment row) { return json.readValue(row.getConfiguration(), RecruitmentConfiguration.class); }
    private List<RecruitmentJudge> activeJudges(Recruitment row) { return judges.findByClubIdAndRecruitmentId(row.getClubId(), row.getId()).stream().filter(judge -> judge.getEndedAt() == null).toList(); }
    private void writableClub(UUID clubId) {
        var club = clubs.find(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
        if (club.dissolved()) throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
    }
    private boolean canView(Recruitment row, UUID actorId) { return scoped.permissionsOf(row.getClubId(), actorId, "RECRUITMENT", row.getId()).roleIdsByPermission().containsKey("REC-01"); }
    private boolean has(UUID clubId, UUID actorId, String code) { var result = permissions.permissionsOf(clubId, actorId); return result.status() == ClubPermissionResult.Status.RESOLVED && result.roleIdsByPermission().containsKey(code); }
    private void member(UUID clubId, UUID actorId) { if (!memberships.findCurrent(clubId, actorId).map(member -> member.status() == MemberStatus.ACTIVE).orElse(false)) throw new BusinessException(ErrorCode.NOT_A_MEMBER); }
    private void require(UUID clubId, UUID actorId, String code) { member(clubId, actorId); if (!has(clubId, actorId, code)) throw new BusinessException(ErrorCode.FORBIDDEN); }
    private void version(Long expected, long actual) { if (!Objects.equals(expected, actual)) throw new BusinessException(ErrorCode.VERSION_CONFLICT); }
    private void invalid(String field) { throw new BusinessException(ErrorCode.VALIDATION).withFieldError(field, "validation.recruitment.field"); }
    private String status(Recruitment row) { var now = Instant.now(clock); return row.getClosedAt() != null ? "CLOSED" : now.isBefore(row.getOpensAt()) ? "UPCOMING" : now.isBefore(row.getClosesAt()) ? "OPEN" : "REVIEWING"; }
    private void record(Recruitment row, UUID actorId, String action, String before, String reason) { audit.record(new AuditEntry(row.getClubId(), actorId, action, "RECRUITMENT", row.getId(), reason, before, json.writeValueAsString(response(row, actorId)))); }
}

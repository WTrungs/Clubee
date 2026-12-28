package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RecruitmentRoleSourceServiceTest {
    @Mock RecruitmentRepository recruitments;
    @Mock RecruitmentJudgeRepository judges;

    @Test
    void scopeAndAssignmentRequireMatchingClubAndUnclosedRecruitment() {
        var club = UUID.randomUUID();
        var otherClub = UUID.randomUUID();
        var id = UUID.randomUUID();
        var person = UUID.randomUUID();
        var row = Recruitment.create(club, person, "Đợt tuyển mẫu", "", Instant.EPOCH, Instant.EPOCH.plusSeconds(60), "{}");
        ReflectionTestUtils.setField(row, "id", id);
        when(recruitments.findByClubIdAndId(club, id)).thenReturn(Optional.of(row));
        var source = new RecruitmentRoleSourceService(recruitments, judges);
        assertThat(source.findScope(club, id)).hasValueSatisfying(scope -> {
            assertThat(scope.id()).isEqualTo(id);
            assertThat(scope.name()).isEqualTo("Đợt tuyển mẫu");
            assertThat(scope.open()).isTrue();
        });
        assertThat(source.assigned(club, id, person)).isFalse();
        when(judges.existsByClubIdAndRecruitmentIdAndAccountIdAndEndedAtIsNull(club, id, person)).thenReturn(true);
        assertThat(source.assigned(club, id, person)).isTrue();
        assertThat(source.findScope(otherClub, id)).isEmpty();
        assertThat(source.assigned(otherClub, id, person)).isFalse();
        verify(judges, never()).existsByClubIdAndRecruitmentIdAndAccountIdAndEndedAtIsNull(otherClub, id, person);
        row.close(Instant.EPOCH.plusSeconds(120), "Dừng tuyển");
        clearInvocations(judges);
        assertThat(source.findScope(club, id)).hasValueSatisfying(scope -> assertThat(scope.open()).isFalse());
        assertThat(source.assigned(club, id, person)).isFalse();
        verifyNoInteractions(judges);
    }
}

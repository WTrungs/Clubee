package com.clubee.server.modules.contribution.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.contribution.dto.AdjustContributionRequest;
import com.clubee.server.modules.contribution.dto.ContributionRecordResponse;
import com.clubee.server.modules.contribution.dto.LeaderboardResponse;
import com.clubee.server.modules.contribution.dto.LeaderboardRowResponse;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.UpdateContributionRulesRequest;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.service.ContributionExportService;
import com.clubee.server.modules.contribution.service.ContributionRulesService;
import com.clubee.server.modules.contribution.service.ContributionService;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = { ContributionController.class, MyContributionController.class })
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class ContributionControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	private static final ReportRange RANGE = new ReportRange("Tháng 12/2026", LocalDate.of(2026, 12, 1),
		LocalDate.of(2026, 12, 31));

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ContributionRulesService rulesService;

	@MockitoBean
	private ContributionService contributionService;

	@MockitoBean
	private ContributionExportService exportService;

	@Test
	void rulesNeedSession() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/contribution-rules", CLUB_ID))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void updateRulesPassesBodyAndNeedsCsrf() throws Exception {
		String body = """
			{"rules": {"attendance": {"PRESENT": 10, "LATE": 5, "EXCUSED": 0, "ABSENT": -5}, "taskDone": 8,
			 "taskLatePenalty": 3, "eventRoles": {"EVENT_LEAD": 20, "SUBCOMMITTEE_LEAD": 15, "MEMBER": 10,
			 "COLLABORATOR": 5}}, "version": 2}
			""";
		mockMvc.perform(put("/api/v1/clubs/{clubId}/contribution-rules", CLUB_ID).with(user())
			.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/v1/clubs/{clubId}/contribution-rules", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk());

		verify(rulesService).update(eq(CLUB_ID), eq(USER.id()), eq(new UpdateContributionRulesRequest(
			new UpdateContributionRulesRequest.Rules(Map.of("PRESENT", 10, "LATE", 5, "EXCUSED", 0, "ABSENT", -5), 8, 3,
				Map.of("EVENT_LEAD", 20, "SUBCOMMITTEE_LEAD", 15, "MEMBER", 10, "COLLABORATOR", 5)), 2L)));
	}

	@Test
	void adjustReturnsCreatedRecord() throws Exception {
		UUID memberId = UUID.randomUUID();
		when(contributionService.adjust(eq(CLUB_ID), eq(USER.id()), any())).thenReturn(new ContributionRecordResponse(
			UUID.randomUUID(), new PersonRefResponse(memberId, "Nguyễn Văn An"), ContributionSource.MANUAL, null,
			"Điều chỉnh thủ công", "Cộng điểm", 5, Instant.parse("2026-12-18T03:00:00Z"),
			new PersonRefResponse(USER.id(), "Lê Chủ Nhiệm"), "Hỗ trợ trực"));

		mockMvc.perform(post("/api/v1/clubs/{clubId}/contribution-adjustments", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"userId\": \"%s\", \"points\": 5, \"reason\": \"Hỗ trợ trực\"}".formatted(memberId)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.source").value("MANUAL"))
			.andExpect(jsonPath("$.ref").isEmpty())
			.andExpect(jsonPath("$.at").value("2026-12-18T03:00:00Z"))
			.andExpect(jsonPath("$.adjustedBy.fullName").value("Lê Chủ Nhiệm"));
		verify(contributionService).adjust(CLUB_ID, USER.id(), new AdjustContributionRequest(memberId.toString(), 5,
			"Hỗ trợ trực"));
	}

	@Test
	void listPassesPeriodSearchAndPage() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/contributions", CLUB_ID).with(user())
			.param("period", "MONTH").param("key", "2026-12").param("q", "an").param("page", "2"))
			.andExpect(status().isOk());
		verify(contributionService).members(CLUB_ID, USER.id(), new ReportPeriodQuery("MONTH", "2026-12", null, null),
			"an", 2);
	}

	@Test
	void memberDetailPassesRawUserId() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/contributions/{userId}", CLUB_ID, "abc").with(user())
			.param("period", "CUSTOM").param("from", "2026-01-01").param("to", "2026-12-31"))
			.andExpect(status().isOk());
		verify(contributionService).member(CLUB_ID, USER.id(), "abc",
			new ReportPeriodQuery("CUSTOM", null, "2026-01-01", "2026-12-31"));
	}

	@Test
	void leaderboardWritesIsMeFlag() throws Exception {
		LeaderboardRowResponse me = new LeaderboardRowResponse(1, new PersonRefResponse(USER.id(), "Nguyễn Văn An"),
			null, 15, true);
		when(contributionService.leaderboard(eq(CLUB_ID), eq(USER.id()), any())).thenReturn(new LeaderboardResponse(
			RANGE, List.of(me), me));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/contribution-leaderboard", CLUB_ID).with(user())
			.param("period", "MONTH").param("key", "2026-12"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.rows[0].isMe").value(true))
			.andExpect(jsonPath("$.rows[0].departmentName").isEmpty())
			.andExpect(jsonPath("$.me.rank").value(1))
			.andExpect(jsonPath("$.range.label").value("Tháng 12/2026"));
	}

	@Test
	void disabledLeaderboardIsForbiddenWithCode() throws Exception {
		when(contributionService.leaderboard(eq(CLUB_ID), eq(USER.id()), any()))
			.thenThrow(new BusinessException(ErrorCode.LEADERBOARD_DISABLED));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/contribution-leaderboard", CLUB_ID).with(user()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("LEADERBOARD_DISABLED"));
	}

	@Test
	void myContributionsPassClubAndPeriod() throws Exception {
		mockMvc.perform(get("/api/v1/me/contributions").with(user()).param("clubId", CLUB_ID.toString())
			.param("period", "TERM").param("key", "t1"))
			.andExpect(status().isOk());
		verify(contributionService).mine(USER.id(), CLUB_ID.toString(), new ReportPeriodQuery("TERM", "t1", null,
			null));
	}

	@Test
	void exportDownloadsFileWithoutCaching() throws Exception {
		byte[] bytes = { 1, 2, 3 };
		when(exportService.export(CLUB_ID, USER.id(), "pdf", new ReportPeriodQuery("MONTH", "2026-12", null, null)))
			.thenReturn(new ExportedFile(bytes, "diem-dong-gop-clb-guitar-2026-12-18.pdf", "application/pdf"));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/contribution-report/export", CLUB_ID).with(user())
			.param("format", "pdf").param("period", "MONTH").param("key", "2026-12"))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "application/pdf"))
			.andExpect(header().string("Content-Disposition",
				"attachment; filename=\"diem-dong-gop-clb-guitar-2026-12-18.pdf\"; "
					+ "filename*=UTF-8''diem-dong-gop-clb-guitar-2026-12-18.pdf"))
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(content().bytes(bytes));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}

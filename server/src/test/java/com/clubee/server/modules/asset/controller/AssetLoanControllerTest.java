package com.clubee.server.modules.asset.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.asset.dto.ApproveLoanRequest;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.AssetMemberOptionResponse;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.asset.dto.AssetRefResponse;
import com.clubee.server.modules.asset.dto.LoanBlockerResponse;
import com.clubee.server.modules.asset.dto.LoanPriorityResponse;
import com.clubee.server.modules.asset.dto.LoanProgramOptionResponse;
import com.clubee.server.modules.asset.dto.LoanProgramResponse;
import com.clubee.server.modules.asset.dto.WithdrawLoanRequest;
import com.clubee.server.modules.asset.entity.LoanProgramType;
import com.clubee.server.modules.asset.service.AssetLoanService;
import com.clubee.server.modules.asset.service.AssetOptionService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = AssetLoanController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class AssetLoanControllerTest {

	private static final String BASE = "/api/v1/clubs/{clubId}";

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID LOAN_ID = UUID.randomUUID();

	private static final UUID USER_ID = UUID.randomUUID();

	private static final AssetPersonRef BORROWER = new AssetPersonRef(UUID.randomUUID(), "Lê Hà");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AssetLoanService loanService;

	@MockitoBean
	private AssetOptionService optionService;

	@Test
	void newOperationsNeedASession() throws Exception {
		mockMvc.perform(get(BASE + "/asset-custodian-candidates", CLUB_ID)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(BASE + "/asset-loan-programs", CLUB_ID)).andExpect(status().isUnauthorized());
		mockMvc.perform(post(BASE + "/asset-loans/{loanId}/withdrawal", CLUB_ID, LOAN_ID).with(csrf()))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post(BASE + "/asset-loans/{loanId}/withdrawal", CLUB_ID, LOAN_ID).with(user()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(loanService, optionService);
	}

	@Test
	void listsCustodianCandidatesWithTheKeyword() throws Exception {
		when(optionService.custodianCandidates(CLUB_ID, USER_ID, "hà"))
			.thenReturn(List.of(new AssetMemberOptionResponse(BORROWER.id(), "Lê Hà", null)));

		mockMvc.perform(get(BASE + "/asset-custodian-candidates", CLUB_ID).param("q", "hà").with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(BORROWER.id().toString()))
			.andExpect(jsonPath("$[0].fullName").value("Lê Hà"))
			.andExpect(jsonPath("$[0].departmentName").hasJsonPath());
	}

	@Test
	void listsLoanPrograms() throws Exception {
		UUID eventId = UUID.randomUUID();
		when(optionService.loanPrograms(CLUB_ID, USER_ID)).thenReturn(List.of(new LoanProgramOptionResponse(
			LoanProgramType.EVENT, eventId, "Đêm nhạc", LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 18))));

		mockMvc.perform(get(BASE + "/asset-loan-programs", CLUB_ID).with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].type").value("EVENT"))
			.andExpect(jsonPath("$[0].id").value(eventId.toString()))
			.andExpect(jsonPath("$[0].name").value("Đêm nhạc"))
			.andExpect(jsonPath("$[0].startOn").value("2026-12-17"))
			.andExpect(jsonPath("$[0].endOn").value("2026-12-18"));
	}

	@Test
	void withdrawsWithTheVersionOnly() throws Exception {
		when(loanService.withdraw(CLUB_ID, LOAN_ID, USER_ID, new WithdrawLoanRequest(4L))).thenReturn(loan());

		mockMvc.perform(send("withdrawal", "{\"version\": 4}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("WITHDRAWN"))
			.andExpect(jsonPath("$.withdrawnAt").value("2026-12-05T03:00:00Z"))
			.andExpect(jsonPath("$.borrowerDepartment").hasJsonPath())
			.andExpect(jsonPath("$.program.type").value("EVENT"))
			.andExpect(jsonPath("$.priority.blockers[0].borrower.fullName").value("Lê Hà"))
			.andExpect(jsonPath("$.approveConflicts").isEmpty())
			.andExpect(jsonPath("$.awaitingPickup").value(false))
			.andExpect(jsonPath("$.incidentCount").value(0))
			.andExpect(jsonPath("$.actionRequired").value(false))
			.andExpect(jsonPath("$.version").value(5));
	}

	@Test
	void loanErrorsCarryTheirCodeAndDetail() throws Exception {
		when(loanService.withdraw(any(), any(), any(), any()))
			.thenThrow(new BusinessException(ErrorCode.LOAN_NOT_PENDING));
		when(loanService.approve(any(), any(), any(), eq(new ApproveLoanRequest(4L, false))))
			.thenThrow(new BusinessException(ErrorCode.PRIORITY_CONFLICT, "Lý Tuấn Kiệt"));
		when(loanService.approve(any(), any(), any(), eq(new ApproveLoanRequest(4L, true))))
			.thenThrow(new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE)
				.withDetail("error.asset.rangeShort", "05/12/2026", "06/12/2026", 1));

		mockMvc.perform(send("withdrawal", "{\"version\": 4}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("LOAN_NOT_PENDING"));
		mockMvc.perform(send("approval", "{\"version\": 4}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("PRIORITY_CONFLICT"))
			.andExpect(jsonPath("$.detail")
				.value("Duyệt lượt này sẽ làm Lý Tuấn Kiệt không đủ món dù được ưu tiên hơn."));
		mockMvc.perform(send("approval", "{\"version\": 4, \"acknowledgeConflicts\": true}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.detail").value("Từ 05/12/2026 đến 06/12/2026 chỉ còn 1 chiếc mượn được."));
	}

	private static RequestBuilder send(String command, String body) {
		return post(BASE + "/asset-loans/{loanId}/" + command, CLUB_ID, LOAN_ID)
			.with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private static AssetLoanResponse loan() {
		LoanProgramResponse program = new LoanProgramResponse(LoanProgramType.EVENT, UUID.randomUUID(), "Đêm nhạc");
		LocalDate day = LocalDate.of(2026, 12, 10);
		LoanBlockerResponse blocker = new LoanBlockerResponse(
			UUID.randomUUID(), BORROWER, 1, day, day, "PENDING", program);
		return new AssetLoanResponse(LOAN_ID, new AssetRefResponse(UUID.randomUUID(), "Loa"), BORROWER, null, program,
			1, "Biểu diễn", day, day, "WITHDRAWN", false, false, Instant.parse("2026-12-01T03:00:00Z"), null, null,
			null, null, null, null, null, Instant.parse("2026-12-05T03:00:00Z"),
			new LoanPriorityResponse(2, 2, false, List.of(blocker)), List.of(), 0, false, List.of(), 5);
	}

	private static RequestPostProcessor user() {
		CurrentUser principal = new CurrentUser(USER_ID, "USER");
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}

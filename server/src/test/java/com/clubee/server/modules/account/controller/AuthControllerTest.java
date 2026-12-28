package com.clubee.server.modules.account.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.StudentFixtures;
import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.service.AccountService;
import com.clubee.server.modules.account.service.CurrentUserService;
import com.clubee.server.modules.account.service.EmailVerificationService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {AuthController.class, MeController.class})
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class,
	CurrentUserService.class})
class AuthControllerTest {

	private static final String VALID_REGISTER = """
		{"fullName": "Nguyễn An", "email": "an@example.com", "password": "matkhau123", "studentId": "23520001", "facultyId": "f-se",
			"className": "KTPM2023.1"}
		""";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AccountService accountService;

	@MockitoBean
	private EmailVerificationService emailVerificationService;

	@Test
	void registerReturnsCreatedEmail() throws Exception {
		when(accountService.register(any())).thenReturn(account(AccountStatus.PENDING_VERIFICATION));

		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value("an@example.com"));
	}

	@Test
	void registerRejectsInvalidFields() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"fullName": "A", "email": "khong-phai-email", "password": "ngan", "studentId": "23520001", "facultyId": "f-se",
						"className": "KTPM2023.1"}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"))
			.andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("fullName", "email", "password")));
	}

	@Test
	void registerTrimsFullNameBeforeValidating() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"fullName": " A ", "email": "an@example.com", "password": "matkhau123", "studentId": "23520001", "facultyId": "f-se",
						"className": "KTPM2023.1"}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("fullName"));
	}

	@Test
	void registerAcceptsEmailWithSurroundingSpaces() throws Exception {
		when(accountService.register(any())).thenReturn(account(AccountStatus.PENDING_VERIFICATION));

		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"fullName": "Nguyễn An", "email": " an@example.com ", "password": "matkhau123", "studentId": "23520001", "facultyId": "f-se",
						"className": "KTPM2023.1"}
					"""))
			.andExpect(status().isCreated());
	}

	@Test
	void registerRejectsEmailWithoutDomainDot() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"fullName": "Nguyễn An", "email": "an@example", "password": "matkhau123", "studentId": "23520001", "facultyId": "f-se",
						"className": "KTPM2023.1"}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("email"));
	}

	@Test
	void registerRejectsPasswordLongerThan72Bytes() throws Exception {
		String password = "ắ".repeat(30);

		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"Nguyễn An\", \"email\": \"an@example.com\", \"password\": \"" + password + "\", "
					+ StudentFixtures.fields("an@example.com") + "}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"))
			.andExpect(jsonPath("$.errors[0].field").value("password"));
	}

	@Test
	void registerReportsEveryInvalidFieldTogether() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"fullName": "Nguyễn An", "email": "an@example.com", "password": "ngan", "studentId": "23-52",
						"facultyId": "f-khac", "className": "KTPM2023.1"}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("password", "studentId", "facultyId")));
	}

	@Test
	void registerRejectsClassOfAnotherFaculty() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"fullName": "Nguyễn An", "email": "an@example.com", "password": "matkhau123",
						"studentId": "23520001", "facultyId": "f-se", "className": "KHMT2023.1"}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("className"));
	}

	@Test
	void registerRequiresStudentFields() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"Nguyễn An\", \"email\": \"an@example.com\", \"password\": \"matkhau123\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("studentId", "facultyId")));
	}

	@Test
	void registerReportsTakenEmailOnField() throws Exception {
		when(accountService.register(any()))
			.thenThrow(new BusinessException(ErrorCode.EMAIL_TAKEN).withFieldError("email", "validation.email.taken"));

		mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EMAIL_TAKEN"))
			.andExpect(jsonPath("$.errors[0].field").value("email"));
	}

	@Test
	void writeWithoutCsrfTokenIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
	}

	@Test
	void loginReturnsCurrentUser() throws Exception {
		when(accountService.authenticate(anyString(), anyString())).thenReturn(account(AccountStatus.ACTIVE));

		mockMvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"email": "an@example.com", "password": "matkhau123"}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value("an@example.com"))
			.andExpect(jsonPath("$.accountType").value("USER"))
			.andExpect(jsonPath("$.memberships").isEmpty());
	}

	@Test
	void loginReportsBadCredentials() throws Exception {
		when(accountService.authenticate(anyString(), anyString())).thenThrow(new BusinessException(ErrorCode.BAD_CREDENTIALS));

		mockMvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"email": "an@example.com", "password": "saimatkhau"}
					"""))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"))
			.andExpect(jsonPath("$.detail").value("Email hoặc mật khẩu không đúng."));
	}

	@Test
	void meWithoutSessionReturnsProblemAndIssuesCsrfCookie() throws Exception {
		mockMvc.perform(get("/api/v1/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
			.andExpect(cookie().exists("XSRF-TOKEN"));
	}

	@Test
	void meReturnsCurrentUser() throws Exception {
		Account account = account(AccountStatus.ACTIVE);
		CurrentUser user = new CurrentUser(account.getId(), "USER");
		when(accountService.getCurrent(account.getId())).thenReturn(account);

		mockMvc.perform(get("/api/v1/me")
				.with(authentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(account.getId().toString()))
			.andExpect(jsonPath("$.staffEvents").isEmpty());
	}

	@Test
	void resendVerificationNeedsNoSessionAndIsAccepted() throws Exception {
		mockMvc.perform(post("/api/v1/auth/email-verification-requests").with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"an@example.com\"}"))
			.andExpect(status().isAccepted());
		verify(emailVerificationService).resend("an@example.com");
	}

	@Test
	void resendVerificationWithoutCsrfTokenIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/auth/email-verification-requests")
				.contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"an@example.com\"}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(emailVerificationService);
	}

	@Test
	void emailVerificationNeedsNoSession() throws Exception {
		mockMvc.perform(post("/api/v1/auth/email-verifications/abc/completion").with(csrf()))
			.andExpect(status().isNoContent());
		verify(emailVerificationService).complete("abc");
	}

	@Test
	void emailVerificationWithoutCsrfTokenIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/auth/email-verifications/abc/completion"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(emailVerificationService);
	}

	@Test
	void emailVerificationReportsUsedLink() throws Exception {
		doThrow(new BusinessException(ErrorCode.VERIFICATION_LINK_USED)).when(emailVerificationService).complete("abc");

		mockMvc.perform(post("/api/v1/auth/email-verifications/abc/completion").with(csrf()))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("VERIFICATION_LINK_USED"));
	}

	@Test
	void logoutAlwaysReturnsNoContent() throws Exception {
		mockMvc.perform(post("/api/v1/auth/logout").with(csrf()))
			.andExpect(status().isNoContent());
	}

	private static Account account(AccountStatus status) {
		Account account = Account.register("an@example.com", "Nguyễn An", "hash");
		ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(account, "status", status);
		return account;
	}

}

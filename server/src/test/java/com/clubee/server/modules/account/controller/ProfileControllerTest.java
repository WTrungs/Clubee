package com.clubee.server.modules.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.modules.account.service.AvatarService;
import com.clubee.server.modules.account.service.ProfileService;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = ProfileController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class})
class ProfileControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ProfileService profileService;

	@MockitoBean
	private AvatarService avatarService;

	@Test
	void avatarNeedsSession() throws Exception {
		mockMvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "a.png", "image/png", new byte[] {1}))
				.with(csrf()))
			.andExpect(status().isUnauthorized());
		verifyNoInteractions(avatarService);
	}

	@Test
	void avatarNeedsCsrfToken() throws Exception {
		mockMvc.perform(multipart("/api/v1/me/avatar").file(new MockMultipartFile("file", "a.png", "image/png", new byte[] {1}))
				.with(user()))
			.andExpect(status().isForbidden());
		verifyNoInteractions(avatarService);
	}

	@Test
	void profileNeedsSession() throws Exception {
		mockMvc.perform(get("/api/v1/me/profile"))
			.andExpect(status().isUnauthorized());
		verifyNoInteractions(profileService);
	}

	@Test
	void updateNeedsSession() throws Exception {
		mockMvc.perform(patch("/api/v1/me/profile").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"Nguyễn An\", \"phone\": null, \"birthDate\": null, \"version\": 0}"))
			.andExpect(status().isUnauthorized());
		verifyNoInteractions(profileService);
	}

	@Test
	void emailChangeNeedsSession() throws Exception {
		mockMvc.perform(post("/api/v1/me/email-change-requests").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"newEmail\": \"moi@example.com\", \"currentPassword\": \"matkhau123\"}"))
			.andExpect(status().isUnauthorized());
		verifyNoInteractions(profileService);
	}

	@Test
	void updateNeedsCsrfToken() throws Exception {
		mockMvc.perform(patch("/api/v1/me/profile").with(user()).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(profileService);
	}

	@ParameterizedTest
	@ValueSource(strings = {"fullName", "phone", "birthDate", "version"})
	void updateRejectsBodyWithoutRequiredField(String missing) throws Exception {
		Map<String, String> fields = new LinkedHashMap<>(Map.of(
			"fullName", "\"Nguyễn An\"", "phone", "null", "birthDate", "null", "version", "0"));
		fields.remove(missing);
		String body = fields.entrySet().stream()
			.map(field -> "\"" + field.getKey() + "\": " + field.getValue())
			.collect(Collectors.joining(", ", "{", "}"));

		mockMvc.perform(patch("/api/v1/me/profile").with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("BAD_REQUEST"));
		verifyNoInteractions(profileService);
	}

	@Test
	void updateAcceptsExplicitNulls() throws Exception {
		mockMvc.perform(patch("/api/v1/me/profile").with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"Nguyễn An\", \"phone\": null, \"birthDate\": null, \"version\": 0}"))
			.andExpect(status().isOk());
		verify(profileService).update(any(), any());
	}

	@Test
	void updateRejectsInvalidNameAndPhone() throws Exception {
		mockMvc.perform(patch("/api/v1/me/profile").with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \" A \", \"phone\": \"12345\", \"birthDate\": null, \"version\": 0}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.length()").value(2));
		verifyNoInteractions(profileService);
	}

	@Test
	void emailChangeRejectsInvalidAddress() throws Exception {
		mockMvc.perform(post("/api/v1/me/email-change-requests").with(user()).with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"newEmail\": \"khong-phai-email\", \"currentPassword\": \"matkhau123\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("newEmail"));
		verifyNoInteractions(profileService);
	}

	private static RequestPostProcessor user() {
		CurrentUser user = new CurrentUser(UUID.randomUUID(), "USER");
		return authentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
	}

}

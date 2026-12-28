package com.clubee.server.modules.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.notification.api.AnnouncementAudienceKind;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.dto.AnnouncementAudienceResponse;
import com.clubee.server.modules.notification.dto.ChannelPreferenceResponse;
import com.clubee.server.modules.notification.dto.DeviceTokenResponse;
import com.clubee.server.modules.notification.dto.NotificationPreferencesResponse;
import com.clubee.server.modules.notification.dto.NotificationSummaryResponse;
import com.clubee.server.modules.notification.dto.RegisterDeviceTokenRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementRequest;
import com.clubee.server.modules.notification.dto.SendAnnouncementResponse;
import com.clubee.server.modules.notification.dto.UnreadCountResponse;
import com.clubee.server.modules.notification.entity.NotificationKind;
import com.clubee.server.modules.notification.service.AnnouncementService;
import com.clubee.server.modules.notification.service.DeviceTokenService;
import com.clubee.server.modules.notification.service.NotificationPreferenceService;
import com.clubee.server.modules.notification.service.NotificationService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = { NotificationController.class, AnnouncementController.class,
	NotificationPreferenceController.class, DeviceTokenController.class })
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class NotificationControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private NotificationService notificationService;

	@MockitoBean
	private AnnouncementService announcementService;

	@MockitoBean
	private NotificationPreferenceService preferenceService;

	@MockitoBean
	private DeviceTokenService deviceTokenService;

	@Test
	void inboxNeedsSession() throws Exception {
		mockMvc.perform(get("/api/v1/me/notifications")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/me/notification-preferences")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/clubs/{clubId}/announcement-audiences", CLUB_ID))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void inboxPassesFiltersAndDefaultPageSize() throws Exception {
		UUID id = UUID.randomUUID();
		when(notificationService.list(USER.id(), "FINANCE", "true", "chi", 0, 20)).thenReturn(new PageResponse<>(
			List.of(new NotificationSummaryResponse(id, NotificationKind.SYSTEM, NotificationCategory.FINANCE,
				"Khoản chi cần duyệt", CLUB_ID, "CLB Guitar", Instant.parse("2026-12-18T03:00:00Z"), null,
				NotificationTarget.finance(CLUB_ID, id), false)), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/me/notifications").param("category", "FINANCE").param("unread", "true")
			.param("q", "chi").with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].kind").value("SYSTEM"))
			.andExpect(jsonPath("$.content[0].target.type").value("FINANCE"))
			.andExpect(jsonPath("$.content[0].target.id").value(id.toString()))
			.andExpect(jsonPath("$.content[0].readAt").isEmpty());
	}

	@Test
	void unreadCountAndReadAll() throws Exception {
		when(notificationService.unreadCount(USER.id())).thenReturn(new UnreadCountResponse(3));

		mockMvc.perform(get("/api/v1/me/notifications/unread-count").with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.count").value(3));
		mockMvc.perform(post("/api/v1/me/notifications/read-all").with(user()).with(csrf()))
			.andExpect(status().isNoContent());
		verify(notificationService).markAllRead(USER.id());
	}

	@Test
	void detailProblemNamesTheClub() throws Exception {
		when(notificationService.get(USER.id(), "n1")).thenThrow(new BusinessException(ErrorCode.NOT_A_MEMBER)
			.withDetail("error.notification.notMember", "CLB Guitar"));

		mockMvc.perform(get("/api/v1/me/notifications/{id}", "n1").with(user()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("NOT_A_MEMBER"))
			.andExpect(jsonPath("$.detail")
				.value("Bạn không còn là thành viên CLB Guitar nên không xem được nội dung thông báo."));
	}

	@Test
	void sendAnnouncementReturnsCreated() throws Exception {
		UUID id = UUID.randomUUID();
		when(announcementService.send(eq(CLUB_ID), eq(USER.id()), any())).thenReturn(new SendAnnouncementResponse(id,
			12));

		mockMvc.perform(post("/api/v1/clubs/{clubId}/announcements", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
				{"audience":{"kind":"CLUB","scopeId":"%s"},"title":"Họp CLB","body":"Tối thứ Sáu","sendEmail":true}
				""".formatted(CLUB_ID)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.recipientCount").value(12));

		ArgumentCaptor<SendAnnouncementRequest> request = ArgumentCaptor.forClass(SendAnnouncementRequest.class);
		verify(announcementService).send(eq(CLUB_ID), eq(USER.id()), request.capture());
		assertThat(request.getValue().sendEmail()).isEqualTo(true);
		assertThat(request.getValue().audience().kind()).isEqualTo("CLUB");
	}

	@Test
	void audiencesAndNoRecipients() throws Exception {
		when(announcementService.audiences(CLUB_ID, USER.id())).thenReturn(List.of(new AnnouncementAudienceResponse(
			AnnouncementAudienceKind.CLUB, CLUB_ID, "Toàn CLB", 24)));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/announcement-audiences", CLUB_ID).with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].label").value("Toàn CLB"))
			.andExpect(jsonPath("$[0].recipientCount").value(24));

		when(announcementService.send(eq(CLUB_ID), eq(USER.id()), any()))
			.thenThrow(new BusinessException(ErrorCode.NO_RECIPIENTS));
		mockMvc.perform(post("/api/v1/clubs/{clubId}/announcements", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().is(422))
			.andExpect(jsonPath("$.code").value("NO_RECIPIENTS"));
	}

	@Test
	void preferencesRoundTripAndConflict() throws Exception {
		when(preferenceService.get(USER.id())).thenReturn(new NotificationPreferencesResponse(List.of(
			new ChannelPreferenceResponse(NotificationCategory.ANNOUNCEMENT, true, false)), null, 0));
		mockMvc.perform(get("/api/v1/me/notification-preferences").with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.categories[0].category").value("ANNOUNCEMENT"))
			.andExpect(jsonPath("$.categories[0].push").value(false))
			.andExpect(jsonPath("$.version").value(0));

		when(preferenceService.update(eq(USER.id()), any())).thenThrow(new BusinessException(
			ErrorCode.VERSION_CONFLICT).withDetail("error.notification.version.preferences"));
		mockMvc.perform(put("/api/v1/me/notification-preferences").with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"categories\":[],\"version\":4}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
	}

	@Test
	void registersDeviceTokenOnlyWithSessionAndCsrf() throws Exception {
		String body = "{\"token\":\"fcm:abc\",\"platform\":\"ANDROID\"}";
		when(deviceTokenService.register(eq(USER.id()), anyString(),
			eq(new RegisterDeviceTokenRequest("fcm:abc", "ANDROID"))))
			.thenReturn(new DeviceTokenResponse(true));

		mockMvc.perform(post("/api/v1/me/device-tokens").with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.registered").value(true));
		mockMvc.perform(post("/api/v1/me/device-tokens").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/me/device-tokens").with(user()).contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}

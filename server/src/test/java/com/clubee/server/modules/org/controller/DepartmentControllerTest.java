package com.clubee.server.modules.org.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.clubee.server.modules.org.dto.CloseDepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentRequest;
import com.clubee.server.modules.org.dto.DepartmentResponse;
import com.clubee.server.modules.org.dto.UpdateDepartmentRequest;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.service.DepartmentService;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(DepartmentController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class DepartmentControllerTest {

	private static final String LIST = "/api/v1/clubs/{club}/departments";
	private static final String ITEM = LIST + "/{department}";
	private static final String TRANSITIONS = ITEM + "/transitions";

	@Autowired private MockMvc mvc;
	@MockitoBean private DepartmentService service;
	private final CurrentUser viewer = new CurrentUser(UUID.randomUUID(), "USER");
	private final UUID club = UUID.randomUUID();
	private final UUID department = UUID.randomUUID();

	@Test
	void authenticationAndCsrfProtectEveryOperation() throws Exception {
		mvc.perform(get(LIST, club)).andExpect(status().isUnauthorized());
		for (var write : List.of(post(LIST, club), patch(ITEM, club, department), post(TRANSITIONS, club, department))) {
			mvc.perform(write.with(user()).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
		}
		verifyNoInteractions(service);
	}

	@Test
	void listPassesTheFilterAndReturnsAnArray() throws Exception {
		when(service.list(club, viewer.id(), "CLOSED")).thenReturn(List.of(response(DepartmentStatus.CLOSED)));
		mvc.perform(get(LIST, club).param("status", "CLOSED").with(user())).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(department.toString()))
			.andExpect(jsonPath("$[0].status").value("CLOSED"))
			.andExpect(jsonPath("$[0].closedOn").value("2026-12-23"))
			.andExpect(jsonPath("$[0].leads").isArray())
			.andExpect(jsonPath("$[0].memberCount").value(3))
			.andExpect(jsonPath("$[0].openTaskCount").value(0))
			.andExpect(jsonPath("$[0].overdueTaskCount").value(0))
			.andExpect(jsonPath("$[0].dueSoonTaskCount").value(0))
			.andExpect(jsonPath("$[0].allowedActions[0]").value("EDIT"))
			.andExpect(jsonPath("$[0].version").value(4));
		mvc.perform(get(LIST, club).with(user())).andExpect(status().isOk());
		verify(service).list(club, viewer.id(), null);
	}

	@Test
	void createReturnsCreatedAndLeavesValidationToTheService() throws Exception {
		when(service.create(club, viewer.id(), new DepartmentRequest("Nội dung", "Viết bài")))
			.thenReturn(response(DepartmentStatus.ACTIVE));
		mvc.perform(write(post(LIST, club), "{\"name\": \"Nội dung\", \"description\": \"Viết bài\"}"))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Nội dung"))
			.andExpect(jsonPath("$.closedOn").isEmpty()).andExpect(jsonPath("$.closeReason").isEmpty());
		when(service.create(club, viewer.id(), new DepartmentRequest(null, null)))
			.thenThrow(new BusinessException(ErrorCode.VALIDATION).withDetail("error.department.validation")
				.withFieldError("name", "validation.department.name"));
		mvc.perform(write(post(LIST, club), "{}")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"))
			.andExpect(jsonPath("$.detail").value("Thông tin ban chưa hợp lệ."))
			.andExpect(jsonPath("$.errors[0].field").value("name"))
			.andExpect(jsonPath("$.errors[0].message").value("Tên ban cần từ 2 đến 80 ký tự."));
	}

	@Test
	void updateMapsBodyAndErrors() throws Exception {
		when(service.update(club, viewer.id(), department, new UpdateDepartmentRequest("Nội dung", "", 4L)))
			.thenReturn(response(DepartmentStatus.ACTIVE));
		mvc.perform(write(patch(ITEM, club, department), "{\"name\": \"Nội dung\", \"description\": \"\", \"version\": 4}"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(department.toString()));
		when(service.update(club, viewer.id(), department, new UpdateDepartmentRequest(null, null, null)))
			.thenThrow(new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.department.versionConflict"),
				new BusinessException(ErrorCode.DEPARTMENT_NOT_FOUND), new BusinessException(ErrorCode.DEPARTMENT_CLOSED));
		mvc.perform(write(patch(ITEM, club, department), "{}")).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("Ban vừa được người khác cập nhật. Tải lại để xem thông tin mới nhất."));
		mvc.perform(write(patch(ITEM, club, department), "{}")).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DEPARTMENT_NOT_FOUND"))
			.andExpect(jsonPath("$.detail").value("Không tìm thấy ban."));
		mvc.perform(write(patch(ITEM, club, department), "{}")).andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("DEPARTMENT_CLOSED"))
			.andExpect(jsonPath("$.detail").value("Ban đã đóng chỉ để tra cứu, không sửa được."));
	}

	@Test
	void transitionNamesWhatStillBlocksClosing() throws Exception {
		var request = new CloseDepartmentRequest("CLOSE", "Sáp nhập", 4L);
		when(service.transition(club, viewer.id(), department, request)).thenReturn(response(DepartmentStatus.CLOSED))
			.thenThrow(new BusinessException(ErrorCode.DEPARTMENT_NOT_EMPTY, "Nội dung", 3),
				new BusinessException(ErrorCode.DEPARTMENT_HAS_POSITIONS, "Nội dung", "Trưởng ban Nội dung Lê Minh"));
		String body = "{\"action\": \"CLOSE\", \"reason\": \"Sáp nhập\", \"version\": 4}";
		mvc.perform(write(post(TRANSITIONS, club, department), body)).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("CLOSED"));
		mvc.perform(write(post(TRANSITIONS, club, department), body)).andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("DEPARTMENT_NOT_EMPTY"))
			.andExpect(jsonPath("$.detail").value("Ban Nội dung còn 3 thành viên có ban chính là ban này. "
				+ "Chuyển họ sang ban khác bằng nút Chuyển thành viên trước khi đóng."));
		mvc.perform(write(post(TRANSITIONS, club, department), body)).andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("DEPARTMENT_HAS_POSITIONS"))
			.andExpect(jsonPath("$.detail").value("Ban Nội dung còn chức vụ chưa kết thúc (Trưởng ban Nội dung Lê Minh). "
				+ "Thu hồi trước khi đóng ban."));
	}

	private DepartmentResponse response(DepartmentStatus status) {
		boolean closed = status == DepartmentStatus.CLOSED;
		return new DepartmentResponse(department, "Nội dung", "Viết bài", status, closed ? LocalDate.of(2026, 12, 23) : null,
			closed ? "Sáp nhập" : null, List.of(), 3, 0, 0, 0, List.of("EDIT"), 4);
	}

	private MockHttpServletRequestBuilder write(MockHttpServletRequestBuilder request, String body) {
		return request.with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(viewer, null, viewer.authorities()));
	}

}

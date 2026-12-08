package com.clubee.server.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class ActiveAccountFilterTest {

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void keepsSessionOnlyWhileTheAccountIsActive(boolean active) throws Exception {
		CurrentUser user = new CurrentUser(UUID.randomUUID(), "USER");
		SecurityContextHolder.getContext()
			.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
		MockHttpSession session = new MockHttpSession();
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setSession(session);
		MockFilterChain chain = new MockFilterChain();

		new ActiveAccountFilter(accountId -> active).doFilter(request, new MockHttpServletResponse(), chain);

		assertThat(session.isInvalid()).isEqualTo(!active);
		assertThat(SecurityContextHolder.getContext().getAuthentication() != null).isEqualTo(active);
		assertThat(chain.getRequest()).isSameAs(request);
	}

}

package com.clubee.server.modules.notification.service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
class FcmAccount {

	private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

	private final String projectId;

	private final GoogleCredentials credentials;

	FcmAccount(@Value("${clubee.push.service-account}") String encodedKey) {
		ServiceAccountCredentials serviceAccount = read(encodedKey);
		projectId = serviceAccount == null ? null : serviceAccount.getProjectId();
		credentials = serviceAccount == null
			? null
			: serviceAccount.createWithCustomRetryStrategy(false).createScoped(SCOPE);
	}

	boolean isReady() {
		return credentials != null;
	}

	String projectId() {
		return projectId;
	}

	String accessToken() throws IOException {
		credentials.refreshIfExpired();
		return credentials.getAccessToken().getTokenValue();
	}

	private static ServiceAccountCredentials read(String encodedKey) {
		if (encodedKey.isBlank()) {
			log.info("Push is disabled: FCM_SERVICE_ACCOUNT_BASE64 is not set");
			return null;
		}
		try {
			byte[] key = Base64.getMimeDecoder().decode(encodedKey);
			ServiceAccountCredentials serviceAccount = ServiceAccountCredentials.fromStream(new ByteArrayInputStream(key));
			if (serviceAccount.getProjectId() == null || serviceAccount.getProjectId().isBlank()) {
				throw new IOException("project_id");
			}
			return serviceAccount;
		}
		catch (IOException | RuntimeException ex) {
			log.warn("Push is disabled: FCM_SERVICE_ACCOUNT_BASE64 is not a valid service account key ({})",
				ex.getClass().getSimpleName());
			return null;
		}
	}

}

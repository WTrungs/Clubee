package com.clubee.server.modules.file.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class S3ObjectStoreTest {

	@ParameterizedTest
	@CsvSource({"'', secret", "key, ''", "'', ''"})
	void refusesMissingCredentialsWhenTheyAreRequired(String accessKey, String secretKey) {
		assertThatThrownBy(() -> store(accessKey, secretKey, true))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("AWS_ACCESS_KEY_ID");
	}

	@Test
	void allowsAnonymousAccessWhenCredentialsAreOptional() {
		assertThatCode(() -> store("", "", false).close()).doesNotThrowAnyException();
	}

	private static S3ObjectStore store(String accessKey, String secretKey, boolean required) {
		return new S3ObjectStore(new StorageProperties(
			URI.create("http://localhost:8333"), "us-east-1", "clubee", accessKey, secretKey, required));
	}

}

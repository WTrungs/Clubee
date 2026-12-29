package com.clubee.server.modules.file.service;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("clubee.storage")
record StorageProperties(URI endpoint, String region, String bucket, String accessKey, String secretKey,
		boolean requireCredentials) {

}

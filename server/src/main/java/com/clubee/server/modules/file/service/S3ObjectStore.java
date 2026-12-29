package com.clubee.server.modules.file.service;

import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

@Component
@EnableConfigurationProperties(StorageProperties.class)
class S3ObjectStore implements ObjectStore {

	private final S3Client client;

	private final String bucket;

	private volatile boolean bucketReady;

	S3ObjectStore(StorageProperties properties) {
		this.bucket = properties.bucket();
		this.client = S3Client.builder()
			.endpointOverride(properties.endpoint())
			.region(Region.of(properties.region()))
			.credentialsProvider(credentials(properties))
			.forcePathStyle(true)
			.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
			.responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
			.build();
	}

	@Override
	public void put(String key, String contentType, byte[] content) {
		ensureBucket();
		client.putObject(request -> request.bucket(bucket).key(key).contentType(contentType),
			RequestBody.fromBytes(content));
	}

	@Override
	public byte[] get(String key) {
		return client.getObjectAsBytes(request -> request.bucket(bucket).key(key)).asByteArray();
	}

	@PreDestroy
	void close() {
		client.close();
	}

	private void ensureBucket() {
		if (bucketReady) {
			return;
		}
		try {
			client.headBucket(request -> request.bucket(bucket));
		}
		catch (NoSuchBucketException ex) {
			createBucket();
		}
		bucketReady = true;
	}

	private void createBucket() {
		try {
			client.createBucket(request -> request.bucket(bucket));
		}
		catch (BucketAlreadyOwnedByYouException ignored) {
			bucketReady = true;
		}
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private static AwsCredentialsProvider credentials(StorageProperties properties) {
		if (isBlank(properties.accessKey()) || isBlank(properties.secretKey())) {
			if (properties.requireCredentials()) {
				throw new IllegalStateException("AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY are required");
			}
			if (isBlank(properties.accessKey())) {
				return AnonymousCredentialsProvider.create();
			}
		}
		return StaticCredentialsProvider.create(
			AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
	}

}

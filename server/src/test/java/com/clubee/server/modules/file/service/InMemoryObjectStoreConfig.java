package com.clubee.server.modules.file.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class InMemoryObjectStoreConfig {

	@Bean
	@Primary
	ObjectStore inMemoryObjectStore() {
		Map<String, byte[]> objects = new ConcurrentHashMap<>();
		return new ObjectStore() {

			@Override
			public void put(String key, String contentType, byte[] content) {
				objects.put(key, content.clone());
			}

			@Override
			public byte[] get(String key) {
				return objects.get(key).clone();
			}

		};
	}

}

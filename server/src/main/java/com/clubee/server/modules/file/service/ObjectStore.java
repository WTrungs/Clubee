package com.clubee.server.modules.file.service;

interface ObjectStore {

	void put(String key, String contentType, byte[] content);

	byte[] get(String key);

}

package com.clubee.server.common.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Converter
public class JsonObjectConverter implements AttributeConverter<Map<String, Object>, String> {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static final TypeReference<LinkedHashMap<String, Object>> TYPE = new TypeReference<>() {
	};

	@Override
	public String convertToDatabaseColumn(Map<String, Object> value) {
		return value == null ? null : MAPPER.writeValueAsString(value);
	}

	@Override
	public Map<String, Object> convertToEntityAttribute(String json) {
		return json == null ? null : MAPPER.readValue(json, TYPE);
	}

}

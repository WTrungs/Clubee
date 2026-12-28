package com.clubee.server.modules.recruitment.entity;

import jakarta.persistence.AttributeConverter;
import java.util.List;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

abstract class JsonListConverter<T> implements AttributeConverter<List<T>, String> {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private final JavaType type;

    JsonListConverter(Class<T> element) {
        type = MAPPER.getTypeFactory().constructCollectionType(List.class, element);
    }

    @Override
    public String convertToDatabaseColumn(List<T> value) {
        return value == null ? null : MAPPER.writeValueAsString(value);
    }

    @Override
    public List<T> convertToEntityAttribute(String json) {
        return json == null ? null : MAPPER.readValue(json, type);
    }
}

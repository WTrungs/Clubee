package com.clubee.server.modules.recruitment.entity;

import jakarta.persistence.Converter;

@Converter
public class DepartmentChoicesConverter extends JsonListConverter<DepartmentChoice> {
    public DepartmentChoicesConverter() {
        super(DepartmentChoice.class);
    }
}

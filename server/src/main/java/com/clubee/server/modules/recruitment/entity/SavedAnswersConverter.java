package com.clubee.server.modules.recruitment.entity;

import jakarta.persistence.Converter;

@Converter
public class SavedAnswersConverter extends JsonListConverter<SavedAnswer> {
    public SavedAnswersConverter() {
        super(SavedAnswer.class);
    }
}

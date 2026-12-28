package com.clubee.server.modules.recruitment.entity;

import jakarta.persistence.Converter;

@Converter
public class CriterionScoresConverter extends JsonListConverter<CriterionScore> {
    public CriterionScoresConverter() {
        super(CriterionScore.class);
    }
}

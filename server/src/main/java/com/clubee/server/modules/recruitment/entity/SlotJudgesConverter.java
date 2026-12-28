package com.clubee.server.modules.recruitment.entity;

import com.clubee.server.modules.account.api.PersonName;
import jakarta.persistence.Converter;

@Converter
public class SlotJudgesConverter extends JsonListConverter<PersonName> {
    public SlotJudgesConverter() {
        super(PersonName.class);
    }
}

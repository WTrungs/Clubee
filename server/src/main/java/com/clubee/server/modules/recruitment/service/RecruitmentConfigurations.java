package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class RecruitmentConfigurations {
    private final JsonMapper json;

    RecruitmentConfiguration of(Recruitment row) {
        return json.readValue(row.getConfiguration(), RecruitmentConfiguration.class);
    }

    String write(RecruitmentConfiguration configuration) {
        return json.writeValueAsString(configuration);
    }
}

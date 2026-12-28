package com.clubee.server.modules.recruitment.dto;

import java.util.List;

public record SubmitApplicationRequest(List<String> choices, List<Answer> answers) {
    @Override
    public String toString() {
        return "SubmitApplicationRequest[]";
    }

    public record Answer(String questionId, String text) {
        @Override
        public String toString() {
            return "Answer[questionId=" + questionId + "]";
        }
    }
}

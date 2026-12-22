package com.clubee.server.modules.task.dto;

import java.time.Instant;
import java.util.List;

public record TaskSubmissionResponse(String note, List<TaskFileRef> attachments, Instant submittedAt) {

}

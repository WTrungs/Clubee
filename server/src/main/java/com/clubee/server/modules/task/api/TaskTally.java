package com.clubee.server.modules.task.api;

public record TaskTally(long doneOnTime, long doneLate, long open, long overdue) {
}

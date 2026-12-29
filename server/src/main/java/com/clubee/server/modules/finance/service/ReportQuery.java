package com.clubee.server.modules.finance.service;

public record ReportQuery(String period, String key, String from, String to, String category, String eventId) {
}

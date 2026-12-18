package com.clubee.server.modules.mail.api;

public record OutgoingMail(String recipient, String subject, String body) {

}

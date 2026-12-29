package com.clubee.server.modules.account.api;

import java.util.UUID;

public record AccountContact(UUID id, String fullName, String email) {
}

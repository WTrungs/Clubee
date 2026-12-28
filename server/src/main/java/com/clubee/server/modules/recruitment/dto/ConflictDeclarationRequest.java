package com.clubee.server.modules.recruitment.dto;

public record ConflictDeclarationRequest(Boolean related, String note) {
    @Override
    public String toString() {
        return "ConflictDeclarationRequest[]";
    }
}

package com.clubee.server.modules.recruitment.api;

public interface RecruitmentProvisioning {
    boolean createIfMissing(RecruitmentSeed seed);
}

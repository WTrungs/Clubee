package com.clubee.server.modules.finance.api;

import java.util.List;
import java.util.UUID;

public interface MemberAdvances {

	List<MemberAdvance> openOf(UUID clubId, UUID requesterId);

}

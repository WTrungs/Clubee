package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.term.api.TermHandoverContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TermHandoverContextService implements TermHandoverContext {
    private final ClubPermissionQuery permissions;

    @Override
    @Transactional(readOnly = true)
    public boolean hasPermission(UUID clubId, UUID accountId, String permission) {
        var result = permissions.permissionsOf(clubId, accountId);
        return result.status() == ClubPermissionResult.Status.RESOLVED
            && result.roleIdsByPermission().containsKey(permission);
    }
}

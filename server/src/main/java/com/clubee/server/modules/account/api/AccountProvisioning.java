package com.clubee.server.modules.account.api;

public interface AccountProvisioning {

	boolean createIfMissing(NewAccount account);

}

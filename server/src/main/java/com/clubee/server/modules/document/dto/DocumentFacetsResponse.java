package com.clubee.server.modules.document.dto;

import java.util.List;

public record DocumentFacetsResponse(
		List<String> tags,
		List<DocumentTermRef> terms,
		List<DocumentOwnerRef> owners) {

}

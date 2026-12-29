package com.clubee.server.modules.club.service;

import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@ControllerAdvice("com.clubee.server.modules")
@RequiredArgsConstructor
class DissolvedClubResponseAdvice implements ResponseBodyAdvice<Object> {

	private static final String ACTIONS = "allowedActions";

	private final ObjectProvider<DissolvedClubs> dissolvedClubs;

	private final JsonMapper jsonMapper;

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return true;
	}

	@Override
	public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
		Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request, ServerHttpResponse response) {
		if (body == null || body instanceof byte[] || request.getMethod() != HttpMethod.GET
				|| !MediaType.APPLICATION_JSON.isCompatibleWith(contentType)
				|| !(request instanceof ServletServerHttpRequest servletRequest)) {
			return body;
		}
		DissolvedClubs clubs = dissolvedClubs.getIfAvailable();
		if (clubs == null || !clubs.ownsRequest(servletRequest.getServletRequest())) {
			return body;
		}
		JsonNode tree = jsonMapper.valueToTree(body);
		keepViewActions(tree);
		return tree;
	}

	private static void keepViewActions(JsonNode node) {
		if (node instanceof ObjectNode object) {
			for (Map.Entry<String, JsonNode> field : List.copyOf(object.properties())) {
				if (field.getKey().equals(ACTIONS) && field.getValue() instanceof ArrayNode actions) {
					ArrayNode kept = object.putArray(ACTIONS);
					actions.forEach(action -> {
						if (action.asString("").startsWith("VIEW_")) {
							kept.add(action);
						}
					});
				}
				else {
					keepViewActions(field.getValue());
				}
			}
		}
		else {
			node.forEach(DissolvedClubResponseAdvice::keepViewActions);
		}
	}

}

package com.clubee.server.common.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	private final transient Object[] args;

	private final Map<String, String> fieldErrorKeys = new LinkedHashMap<>();

	private String detailKey;

	private HttpStatus status;

	public BusinessException(ErrorCode errorCode, Object... args) {
		super(errorCode.name());
		this.errorCode = errorCode;
		this.args = args == null ? new Object[0] : args;
	}

	public BusinessException withFieldError(String field, String messageKey) {
		fieldErrorKeys.put(field, messageKey);
		return this;
	}

	public BusinessException withDetail(String messageKey) {
		detailKey = messageKey;
		return this;
	}

	public BusinessException withStatus(HttpStatus override) {
		status = override;
		return this;
	}

	public HttpStatus getStatus() {
		return status == null ? errorCode.status() : status;
	}

	public String getDetailKey() {
		return detailKey;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

	public Object[] getArgs() {
		return args.clone();
	}

	public Map<String, String> getFieldErrorKeys() {
		return Map.copyOf(fieldErrorKeys);
	}

}

package com.clubee.server.common.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	private final transient Object[] args;

	private final Map<String, String> fieldErrorKeys = new LinkedHashMap<>();

	private String detailKey;

	private transient Object[] detailArgs = new Object[0];

	private HttpStatus status;

	private java.util.List<FieldErrorDetail> errors = java.util.List.of();

	public BusinessException withErrors(java.util.List<FieldErrorDetail> errors) {
		this.errors = java.util.List.copyOf(errors);
		return this;
	}

	public java.util.List<FieldErrorDetail> getErrors() {
		return errors;
	}

	public BusinessException(ErrorCode errorCode, Object... args) {
		super(errorCode.name());
		this.errorCode = errorCode;
		this.args = args == null ? new Object[0] : args;
	}

	public BusinessException withFieldError(String field, String messageKey) {
		fieldErrorKeys.put(field, messageKey);
		return this;
	}

	public BusinessException withDetail(String messageKey, Object... args) {
		detailKey = messageKey;
		detailArgs = args == null ? new Object[0] : args.clone();
		return this;
	}

	public Object[] getDetailArgs() {
		return detailArgs.clone();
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

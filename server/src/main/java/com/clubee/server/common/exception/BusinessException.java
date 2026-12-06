package com.clubee.server.common.exception;

public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	private final transient Object[] args;

	public BusinessException(ErrorCode errorCode, Object... args) {
		super(errorCode.name());
		this.errorCode = errorCode;
		this.args = args == null ? new Object[0] : args;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

	public Object[] getArgs() {
		return args.clone();
	}

}

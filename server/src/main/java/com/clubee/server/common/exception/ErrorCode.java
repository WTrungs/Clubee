package com.clubee.server.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

public enum ErrorCode {

	BAD_REQUEST(HttpStatus.BAD_REQUEST),
	VALIDATION(HttpStatus.BAD_REQUEST),
	UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
	FORBIDDEN(HttpStatus.FORBIDDEN),
	CSRF(HttpStatus.FORBIDDEN),
	NOT_FOUND(HttpStatus.NOT_FOUND),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
	UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE),
	VERSION_CONFLICT(HttpStatus.CONFLICT),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),

	BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED),
	EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN),
	ACCOUNT_LOCKED(HttpStatus.FORBIDDEN),
	EMAIL_TAKEN(HttpStatus.CONFLICT),
	VERIFICATION_LINK_NOT_FOUND(HttpStatus.NOT_FOUND),
	VERIFICATION_LINK_USED(HttpStatus.UNPROCESSABLE_CONTENT),
	VERIFICATION_LINK_EXPIRED(HttpStatus.UNPROCESSABLE_CONTENT),
	RESET_LINK_NOT_FOUND(HttpStatus.NOT_FOUND),
	RESET_LINK_USED(HttpStatus.UNPROCESSABLE_CONTENT),
	RESET_LINK_EXPIRED(HttpStatus.UNPROCESSABLE_CONTENT),
	WRONG_PASSWORD(HttpStatus.BAD_REQUEST),
	INVALID_FILE(HttpStatus.BAD_REQUEST),
	TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
	ADMIN_ONLY(HttpStatus.FORBIDDEN),
	ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND),
	SELF_LOCK(HttpStatus.UNPROCESSABLE_CONTENT),
	ADMIN_TARGET(HttpStatus.UNPROCESSABLE_CONTENT),

	ADMIN_ACCOUNT(HttpStatus.FORBIDDEN),
	CLUB_NOT_FOUND(HttpStatus.NOT_FOUND),
	NOT_A_MEMBER(HttpStatus.FORBIDDEN),
	MEMBERSHIP_PENDING(HttpStatus.FORBIDDEN),
	INVALID_TRANSITION(HttpStatus.UNPROCESSABLE_CONTENT),
	CLUB_DISSOLVED(HttpStatus.UNPROCESSABLE_CONTENT);

	private final HttpStatus status;

	ErrorCode(HttpStatus status) {
		this.status = status;
	}

	public HttpStatus status() {
		return status;
	}

	public String messageKey() {
		return "error." + name();
	}

	public static ErrorCode fromStatus(HttpStatusCode status) {
		return switch (status.value()) {
			case 401 -> UNAUTHENTICATED;
			case 403 -> FORBIDDEN;
			case 404 -> NOT_FOUND;
			case 405 -> METHOD_NOT_ALLOWED;
			case 406, 415 -> UNSUPPORTED_MEDIA_TYPE;
			default -> status.is5xxServerError() ? INTERNAL_ERROR : BAD_REQUEST;
		};
	}

}

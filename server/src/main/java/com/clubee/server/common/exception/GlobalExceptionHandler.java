package com.clubee.server.common.exception;

import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private final MessageSource messageSource;

	@ExceptionHandler(BusinessException.class)
	ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex) {
		return build(ex.getErrorCode(), ex.getArgs());
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ResponseEntity<ProblemDetail> handleVersionConflict(OptimisticLockingFailureException ex) {
		return build(ErrorCode.VERSION_CONFLICT);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) throws Exception {
		if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
			throw ex;
		}
		log.error("Unhandled exception", ex);
		return build(ErrorCode.INTERNAL_ERROR);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(
			MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<Map<String, String>> errors = ex.getBindingResult().getAllErrors().stream()
			.map(error -> Map.of(
				"field", error instanceof FieldError fieldError ? fieldError.getField() : "",
				"message", messageSource.getMessage(error, LocaleContextHolder.getLocale())))
			.toList();
		ProblemDetail problem = problemOf(ErrorCode.VALIDATION, ErrorCode.VALIDATION.status());
		problem.setProperty("errors", errors);
		return ResponseEntity.status(ErrorCode.VALIDATION.status()).headers(headers).body(problem);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(
			Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
		ProblemDetail problem = problemOf(ErrorCode.fromStatus(statusCode), statusCode);
		return super.handleExceptionInternal(ex, problem, headers, statusCode, request);
	}

	private ResponseEntity<ProblemDetail> build(ErrorCode code, Object... args) {
		return ResponseEntity.status(code.status()).body(problemOf(code, code.status(), args));
	}

	private ProblemDetail problemOf(ErrorCode code, HttpStatusCode status, Object... args) {
		String detail = messageSource.getMessage(code.messageKey(), args, code.name(), LocaleContextHolder.getLocale());
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty("code", code.name());
		return problem;
	}

}

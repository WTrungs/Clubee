package com.clubee.server.common.exception;

import jakarta.validation.ConstraintViolationException;
import java.sql.SQLException;
import java.time.DateTimeException;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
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
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final String INVALID_VALUE_CLASS = "22";

	private final ProblemFactory problemFactory;

	@ExceptionHandler(BusinessException.class)
	ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex) {
		List<FieldErrorDetail> errors = new java.util.ArrayList<>(ex.getFieldErrorKeys().entrySet().stream()
			.map(entry -> new FieldErrorDetail(entry.getKey(), problemFactory.message(entry.getValue())))
			.toList());
		errors.addAll(ex.getErrors());
		ProblemDetail problem = problemFactory.withErrors(problemFactory.create(ex.getErrorCode(), ex.getStatus(), ex.getArgs()), errors);
		if (ex.getDetailKey() != null) {
			problem.setDetail(problemFactory.message(ex.getDetailKey(), ex.getDetailArgs()));
		}
		return ResponseEntity.status(ex.getStatus()).body(problem);
	}

	@ExceptionHandler(ConstraintViolationException.class)
	ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex) {
		List<FieldErrorDetail> errors = ex.getConstraintViolations().stream()
			.map(violation -> new FieldErrorDetail(violation.getPropertyPath().toString(), violation.getMessage()))
			.distinct()
			.sorted(Comparator.comparing(FieldErrorDetail::field))
			.toList();
		ProblemDetail problem = problemFactory.withErrors(problemFactory.create(ErrorCode.VALIDATION), errors);
		return ResponseEntity.status(ErrorCode.VALIDATION.status()).body(problem);
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ResponseEntity<ProblemDetail> handleVersionConflict(OptimisticLockingFailureException ex) {
		return build(ErrorCode.VERSION_CONFLICT);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex) throws Exception {
		if (NestedExceptionUtils.getMostSpecificCause(ex) instanceof SQLException cause && cause.getSQLState() != null
				&& cause.getSQLState().startsWith(INVALID_VALUE_CLASS)) {
			log.warn("Database rejected a request value, SQLSTATE {}", cause.getSQLState());
			return build(ErrorCode.BAD_REQUEST);
		}
		return handleUnexpected(ex);
	}

	@ExceptionHandler(DateTimeException.class)
	ResponseEntity<ProblemDetail> handleDateOutOfRange(DateTimeException ex) {
		log.warn("Request carries a date outside the supported range");
		return build(ErrorCode.BAD_REQUEST);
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
		List<FieldErrorDetail> errors = ex.getBindingResult().getAllErrors().stream()
			.map(error -> new FieldErrorDetail(
				error instanceof FieldError fieldError ? fieldError.getField() : "",
				problemFactory.message(error)))
			.toList();
		ProblemDetail problem = problemFactory.withErrors(problemFactory.create(ErrorCode.VALIDATION), errors);
		return ResponseEntity.status(ErrorCode.VALIDATION.status()).headers(headers).body(problem);
	}

	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
			MaxUploadSizeExceededException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = problemFactory.create(ErrorCode.INVALID_FILE);
		return ResponseEntity.status(ErrorCode.INVALID_FILE.status()).headers(headers).body(problem);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(
			Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
		ProblemDetail problem = problemFactory.create(ErrorCode.fromStatus(statusCode), statusCode);
		return super.handleExceptionInternal(ex, problem, headers, statusCode, request);
	}

	private ResponseEntity<ProblemDetail> build(ErrorCode code) {
		return ResponseEntity.status(code.status()).body(problemFactory.create(code));
	}

}

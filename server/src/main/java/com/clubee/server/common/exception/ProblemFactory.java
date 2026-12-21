package com.clubee.server.common.exception;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProblemFactory {

	private final MessageSource messageSource;

	public ProblemDetail create(ErrorCode code, Object... args) {
		return create(code, code.status(), args);
	}

	public ProblemDetail create(ErrorCode code, HttpStatusCode status, Object... args) {
		String detail = messageSource.getMessage(code.messageKey(), args, code.name(), LocaleContextHolder.getLocale());
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty("code", code.name());
		return problem;
	}

	public ProblemDetail withErrors(ProblemDetail problem, List<FieldErrorDetail> errors) {
		if (!errors.isEmpty()) {
			problem.setProperty("errors", errors);
		}
		return problem;
	}

	public String message(String key) {
		return messageSource.getMessage(key, null, key, LocaleContextHolder.getLocale());
	}

	public String message(String key, Object[] args) {
		return messageSource.getMessage(key, args.length == 0 ? null : args, key, LocaleContextHolder.getLocale());
	}

	public String message(MessageSourceResolvable resolvable) {
		return messageSource.getMessage(resolvable, LocaleContextHolder.getLocale());
	}

}

package io.github.chaiwat123431.tracker.error;

import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every error into a problem detail (RFC 9457) with a stable code. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler
	ProblemDetail notLoggedIn(InsufficientAuthenticationException e) {
		return problem(HttpStatus.UNAUTHORIZED, "NOT_LOGGED_IN", "Log in first.");
	}

	@ExceptionHandler
	ProblemDetail loginFailed(AuthenticationException e) {
		return problem(HttpStatus.UNAUTHORIZED, "LOGIN_FAILED", "Wrong username or password.");
	}

	@ExceptionHandler
	ProblemDetail csrfTokenInvalid(CsrfException e) {
		return problem(HttpStatus.FORBIDDEN, "CSRF_TOKEN_INVALID", "The CSRF token is missing or wrong.");
	}

	@ExceptionHandler
	ProblemDetail forbidden(AccessDeniedException e) {
		return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", "Your role does not allow this.");
	}

	@ExceptionHandler
	ProblemDetail refused(ApiException e) {
		return problem(e.getStatus(), e.getCode(), e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail changedBySomeoneElse(OptimisticLockingFailureException e) {
		return problem(HttpStatus.CONFLICT, "STALE_VERSION", "Someone else changed this. Reload and try again.");
	}

	// Without AuthenticationServiceException here, a database failure during login
	// would be reported as a wrong password.
	@ExceptionHandler({ Exception.class, AuthenticationServiceException.class })
	ProblemDetail unexpected(Exception e) {
		log.error("Unexpected error", e);
		return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong on the server.");
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Map<String, String> errors = new TreeMap<>();
		for (FieldError error : e.getBindingResult().getFieldErrors()) {
			errors.put(error.getField(), error.getDefaultMessage());
		}
		e.getBody().setProperty("errors", errors);
		return handleExceptionInternal(e, e.getBody(), headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode status,
			WebRequest request) {
		if (body instanceof ProblemDetail problem) {
			problem.setProperty("code", HttpStatus.valueOf(status.value()).name());
		}
		return super.createResponseEntity(body, headers, status, request);
	}

	private static ProblemDetail problem(HttpStatus status, String code, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty("code", code);
		return problem;
	}

}

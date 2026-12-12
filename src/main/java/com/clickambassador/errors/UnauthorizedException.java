package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code unauthorized} (401): no token, or one that is unknown, revoked or expired. */
public final class UnauthorizedException extends ApiException {
  private static final long serialVersionUID = 1L;

  UnauthorizedException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

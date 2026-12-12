package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code forbidden} (403): missing scope, wrong audience, role too low, or the daily spending cap is reached. */
public final class ForbiddenException extends ApiException {
  private static final long serialVersionUID = 1L;

  ForbiddenException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

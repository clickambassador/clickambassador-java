package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code conflict} (409): the state does not allow it, or an Idempotency-Key was reused for another request. */
public final class ConflictException extends ApiException {
  private static final long serialVersionUID = 1L;

  ConflictException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

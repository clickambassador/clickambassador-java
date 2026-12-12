package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code rate_limited} (429): too many requests this minute; {@link #retryAfter()} says how long to wait. */
public final class RateLimitedException extends ApiException {
  private static final long serialVersionUID = 1L;

  RateLimitedException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code unsupported} (501): the platform cannot do this. Never answered with invented data. */
public final class UnsupportedException extends ApiException {
  private static final long serialVersionUID = 1L;

  UnsupportedException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code internal} (5xx): a fault on the API's side. */
public final class InternalServerException extends ApiException {
  private static final long serialVersionUID = 1L;

  InternalServerException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

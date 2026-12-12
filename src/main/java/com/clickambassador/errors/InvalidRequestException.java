package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code invalid} (422): the input fails its schema ({@link #details()} names the fields) or the domain rejects it. */
public final class InvalidRequestException extends ApiException {
  private static final long serialVersionUID = 1L;

  InvalidRequestException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

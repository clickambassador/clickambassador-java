package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/** {@code not_found} (404): no such thing, or it belongs to another organization or creator. */
public final class NotFoundException extends ApiException {
  private static final long serialVersionUID = 1L;

  NotFoundException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(status, code, message, details, requestId, retryAfter);
  }
}

package com.clickambassador.errors;

/** The API could not be reached, or did not answer in time, after the retries that were allowed. */
public class ApiConnectionException extends ClickAmbassadorException {
  private static final long serialVersionUID = 1L;

  public ApiConnectionException(String message, Throwable cause) {
    super(message, cause);
  }
}

package com.clickambassador.errors;

/** The base of everything this SDK throws for a failed call. */
public class ClickAmbassadorException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ClickAmbassadorException(String message, Throwable cause) {
    super(message, cause);
  }
}

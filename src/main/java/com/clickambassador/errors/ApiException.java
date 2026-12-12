package com.clickambassador.errors;

import java.time.Duration;
import java.util.List;

/**
 * The API answered with an error: {@code { "error": { "code", "message", "details"? } }}. Each code has its own
 * subclass; catch this one for all of them.
 */
public class ApiException extends ClickAmbassadorException {
  private static final long serialVersionUID = 1L;

  /**
   * One problem with the input of an {@code invalid} answer.
   *
   * @param path the field, such as {@code name} or {@code tiers.0.priceCents}
   * @param message what is wrong with it
   */
  public record Detail(String path, String message) {}

  private final int status;
  private final String code;
  private final transient List<Detail> details;
  private final String requestId;
  private final Duration retryAfter;

  ApiException(int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    super(message, null);
    this.status = status;
    this.code = code;
    this.details = details == null ? List.of() : List.copyOf(details);
    this.requestId = requestId;
    this.retryAfter = retryAfter;
  }

  /** The exception for this answer, by its {@code error.code} (or by status when the body has none). */
  public static ApiException of(
      int status, String code, String message, List<Detail> details, String requestId, Duration retryAfter) {
    String kind = code != null ? code : codeOf(status);
    return switch (kind) {
      case "unauthorized" -> new UnauthorizedException(status, kind, message, details, requestId, retryAfter);
      case "forbidden" -> new ForbiddenException(status, kind, message, details, requestId, retryAfter);
      case "not_found" -> new NotFoundException(status, kind, message, details, requestId, retryAfter);
      case "invalid" -> new InvalidRequestException(status, kind, message, details, requestId, retryAfter);
      case "conflict" -> new ConflictException(status, kind, message, details, requestId, retryAfter);
      case "rate_limited" -> new RateLimitedException(status, kind, message, details, requestId, retryAfter);
      case "unsupported" -> new UnsupportedException(status, kind, message, details, requestId, retryAfter);
      case "internal" -> new InternalServerException(status, kind, message, details, requestId, retryAfter);
      default -> new ApiException(status, kind, message, details, requestId, retryAfter);
    };
  }

  private static String codeOf(int status) {
    return switch (status) {
      case 401 -> "unauthorized";
      case 403 -> "forbidden";
      case 404 -> "not_found";
      case 409 -> "conflict";
      case 422 -> "invalid";
      case 429 -> "rate_limited";
      case 501 -> "unsupported";
      default -> status >= 500 ? "internal" : "http_" + status;
    };
  }

  /** The HTTP status. */
  public int status() {
    return status;
  }

  /** The {@code error.code}: unauthorized, forbidden, not_found, invalid, conflict, rate_limited, unsupported or internal. */
  public String code() {
    return code;
  }

  /** The fields the API rejected, for {@code invalid}; empty otherwise. */
  public List<Detail> details() {
    return details;
  }

  /** The request id header of the answer when there is one, for support. May be null. */
  public String requestId() {
    return requestId;
  }

  /** How long the API asked to wait (Retry-After), when it said. May be null. */
  public Duration retryAfter() {
    return retryAfter;
  }
}

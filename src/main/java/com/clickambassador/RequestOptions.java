package com.clickambassador;

import java.time.Duration;

/** Options for one call. Anything left unset falls back to the client's setting. */
public final class RequestOptions {
  private static final RequestOptions NONE = builder().build();

  private final String idempotencyKey;
  private final boolean dryRun;
  private final Duration timeout;
  private final Integer maxRetries;
  private final String apiKey;

  private RequestOptions(Builder builder) {
    this.idempotencyKey = builder.idempotencyKey;
    this.dryRun = builder.dryRun;
    this.timeout = builder.timeout;
    this.maxRetries = builder.maxRetries;
    this.apiKey = builder.apiKey;
  }

  public static Builder builder() {
    return new Builder();
  }

  /** No options. */
  public static RequestOptions none() {
    return NONE;
  }

  /** Shorthand for a dry run. */
  public static RequestOptions dryRun() {
    return builder().dryRun(true).build();
  }

  /** Shorthand for a call with this Idempotency-Key. */
  public static RequestOptions idempotencyKey(String key) {
    return builder().idempotencyKey(key).build();
  }

  String idempotencyKeyOrNull() {
    return idempotencyKey;
  }

  boolean isDryRun() {
    return dryRun;
  }

  Duration timeoutOrNull() {
    return timeout;
  }

  Integer maxRetriesOrNull() {
    return maxRetries;
  }

  String apiKeyOrNull() {
    return apiKey;
  }

  public static final class Builder {
    private String idempotencyKey;
    private boolean dryRun;
    private Duration timeout;
    private Integer maxRetries;
    private String apiKey;

    private Builder() {}

    /**
     * The Idempotency-Key of a mutating call. Without it the client generates one per call, so its own retries
     * are safe; pass your own to make a retry from your side (after a crash, say) safe too.
     */
    public Builder idempotencyKey(String idempotencyKey) {
      this.idempotencyKey = idempotencyKey;
      return this;
    }

    /**
     * Validate and answer as the real call would, changing nothing. Only for operations whose {@link
     * Operation#dryRun()} is true; others throw IllegalArgumentException before anything is sent.
     */
    public Builder dryRun(boolean dryRun) {
      this.dryRun = dryRun;
      return this;
    }

    /** The time one attempt may take. */
    public Builder timeout(Duration timeout) {
      this.timeout = timeout;
      return this;
    }

    /** How often a failed attempt is repeated. 0 turns retries off. */
    public Builder maxRetries(int maxRetries) {
      this.maxRetries = maxRetries;
      return this;
    }

    /** A token for this call only, such as a campaign's conversion secret for {@code conversions.report}. */
    public Builder apiKey(String apiKey) {
      this.apiKey = apiKey;
      return this;
    }

    public RequestOptions build() {
      return new RequestOptions(this);
    }
  }
}

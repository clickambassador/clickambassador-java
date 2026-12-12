package com.clickambassador;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The input of one operation: its query parameters and JSON body. The generated classes in {@code
 * com.clickambassador.params} extend this with one typed builder method per field. A field that was never set is
 * not sent; a field set to null is sent as null (which clears it where the API allows).
 */
public abstract class Params {
  private final Map<String, Object> query;
  private final Map<String, Object> body;
  private final Object rawBody;

  protected Params(Builder<?> builder) {
    for (String name : builder.required) {
      if (!builder.query.containsKey(name) && !builder.body.containsKey(name)) {
        throw new IllegalStateException(getClass().getSimpleName() + " needs " + name);
      }
    }
    this.query = Collections.unmodifiableMap(new LinkedHashMap<>(builder.query));
    this.body = Collections.unmodifiableMap(new LinkedHashMap<>(builder.body));
    this.rawBody = builder.rawBody;
  }

  /** The query parameters that were set. */
  public Map<String, Object> query() {
    return query;
  }

  /** The JSON body: the fields that were set, or the value given whole for a body with several shapes. */
  public Object body() {
    return rawBody != null ? rawBody : body;
  }

  /** The base of the generated builders. */
  public abstract static class Builder<B extends Builder<B>> {
    private final List<String> required;
    private final Map<String, Object> query = new LinkedHashMap<>();
    private final Map<String, Object> body = new LinkedHashMap<>();
    private Object rawBody;

    protected Builder(List<String> required) {
      this.required = required;
    }

    @SuppressWarnings("unchecked")
    private B self() {
      return (B) this;
    }

    protected B putQuery(String name, Object value) {
      query.put(name, value);
      return self();
    }

    protected B putBody(String name, Object value) {
      body.put(name, value);
      return self();
    }

    protected B putRawBody(Object value) {
      rawBody = value;
      return self();
    }
  }
}

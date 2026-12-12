package com.clickambassador;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Calls every operation of the vendored OpenAPI document against a mock that answers with a sample built from the
 * operation's response schema, and checks the generated code sends the right request and loses nothing of the
 * answer: once with every field present, once with only the required ones and nulls where allowed.
 */
class SpecConformanceTest {
  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final JsonNodeFactory F = JsonNodeFactory.instance;
  private final JsonNode spec = read();

  private static JsonNode read() {
    try {
      return MAPPER.readTree(Path.of("openapi/openapi.json").toFile());
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  @Test
  void generatedFromTheVendoredDocument() {
    assertEquals(spec.at("/info/version").asText(), Operations.API_VERSION);
    int count = 0;
    for (JsonNode item : spec.get("paths")) {
      count += item.size();
    }
    assertEquals(count, Operations.all().size());
  }

  @Test
  void everyOperationWithEveryField() throws Exception {
    runAll(true);
  }

  @Test
  void everyOperationWithRequiredFieldsOnly() throws Exception {
    runAll(false);
  }

  private void runAll(boolean full) throws Exception {
    Map<String, JsonNode> answers = new LinkedHashMap<>();
    try (MockApi api = new MockApi(call -> {
      JsonNode answer = answers.get("current");
      return MockApi.Answer.json(200, answer.toString());
    })) {
      ClickAmbassador client = api.client("ca_org_test");
      Iterator<Map.Entry<String, JsonNode>> paths = spec.get("paths").properties().iterator();
      while (paths.hasNext()) {
        Map.Entry<String, JsonNode> path = paths.next();
        Iterator<Map.Entry<String, JsonNode>> methods = path.getValue().properties().iterator();
        while (methods.hasNext()) {
          Map.Entry<String, JsonNode> method = methods.next();
          JsonNode o = method.getValue();
          Operation<?> op = Operations.get(o.get("operationId").asText());
          assertEquals(method.getKey().toUpperCase(), op.method(), op.id());
          assertEquals(path.getKey(), op.path(), op.id());

          Map<String, Object> params = new LinkedHashMap<>();
          for (String name : op.pathParams()) {
            params.put(name, "id-of-" + name);
          }
          for (JsonNode p : o.path("parameters")) {
            if (p.path("in").asText().equals("query") && (full || p.path("required").asBoolean())) {
              params.put(p.get("name").asText(), MAPPER.convertValue(sample(p.get("schema"), true), Object.class));
            }
          }
          JsonNode bodySchema = o.at("/requestBody/content/application~1json/schema");
          JsonNode body = bodySchema.isMissingNode() ? null : sample(bodySchema, full);
          if (body != null) {
            params.putAll(MAPPER.convertValue(body, new TypeReference<Map<String, Object>>() {}));
          }
          JsonNode response = null;
          for (Iterator<Map.Entry<String, JsonNode>> it = o.get("responses").properties().iterator(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> r = it.next();
            if (r.getKey().startsWith("2")) {
              response = sample(r.getValue().at("/content/application~1json/schema"), full);
            }
          }
          answers.put("current", response);

          Object result = client.request(op, params, null);

          MockApi.Call call = api.calls.get(api.calls.size() - 1);
          assertEquals(op.method(), call.method(), op.id());
          String expectedPath = op.path();
          for (String name : op.pathParams()) {
            expectedPath = expectedPath.replace("{" + name + "}", "id-of-" + name);
          }
          assertEquals(expectedPath, call.path(), op.id());
          assertEquals("Bearer ca_org_test", call.header("Authorization"), op.id());
          assertEquals(op.mutates(), call.header("Idempotency-Key") != null, op.id());
          assertEquals(o.at("/x-ca-flags/mutates").asBoolean(), op.mutates(), op.id());
          assertEquals(o.get("x-ca-dry-run").asBoolean(), op.dryRun(), op.id());
          if (body != null) {
            assertEquals(body, MAPPER.readTree(call.body()), op.id() + " body");
          }

          JsonNode expected = stripNulls(op.unwrap() ? response.get("data") : response);
          if (expected == null || expected.isNull()) {
            continue;
          }
          assertNotNull(result, op.id());
          assertEquals(expected, stripNulls(MAPPER.readTree(MAPPER.writeValueAsString(result))), op.id() + " answer");
        }
      }
      assertTrue(api.calls.size() > 200);
    }
  }

  /** A value that fits the schema: everything when full, else only what is required and null where allowed. */
  private JsonNode sample(JsonNode schema, boolean full) {
    if (schema.has("$ref")) {
      String ref = schema.get("$ref").asText();
      return sample(spec.at(ref.substring(1)), full);
    }
    JsonNode variants = schema.has("anyOf") ? schema.get("anyOf") : schema.get("oneOf");
    if (variants != null) {
      JsonNode chosen = null;
      for (JsonNode v : variants) {
        if (v.path("type").asText().equals("null")) {
          if (!full) {
            return F.nullNode();
          }
        } else if (chosen == null) {
          chosen = v;
        }
      }
      return sample(chosen, full);
    }
    if (schema.has("const")) {
      return schema.get("const");
    }
    if (schema.has("enum")) {
      return schema.get("enum").get(0);
    }
    String type = schema.path("type").asText("");
    if (schema.path("type").isArray()) {
      for (JsonNode t : schema.get("type")) {
        if (t.asText().equals("null")) {
          if (!full) {
            return F.nullNode();
          }
        } else {
          type = t.asText();
        }
      }
    }
    switch (type) {
      case "string":
        return F.textNode(schema.path("format").asText().equals("date-time") ? "2026-01-02T03:04:05.000Z" : "text");
      case "integer":
        return F.numberNode(7);
      case "number":
        return F.numberNode(1.5);
      case "boolean":
        return F.booleanNode(true);
      case "array": {
        ArrayNode array = F.arrayNode();
        if (full) {
          array.add(sample(schema.path("items"), true));
        }
        return array;
      }
      case "object": {
        ObjectNode object = F.objectNode();
        Iterator<Map.Entry<String, JsonNode>> props = schema.path("properties").properties().iterator();
        while (props.hasNext()) {
          Map.Entry<String, JsonNode> p = props.next();
          boolean required = false;
          for (JsonNode r : schema.path("required")) {
            required |= r.asText().equals(p.getKey());
          }
          if (full || required) {
            object.set(p.getKey(), sample(p.getValue(), full));
          }
        }
        if (full && schema.path("additionalProperties").isObject()) {
          JsonNode names = schema.at("/propertyNames/enum");
          object.set(names.isArray() ? names.get(0).asText() : "key", sample(schema.get("additionalProperties"), true));
        }
        return object;
      }
      default:
        return F.textNode("anything");
    }
  }

  private static JsonNode stripNulls(JsonNode node) {
    if (node == null) {
      return null;
    }
    if (node.isObject()) {
      ObjectNode copy = F.objectNode();
      node.properties().forEach(e -> {
        if (!e.getValue().isNull()) {
          copy.set(e.getKey(), stripNulls(e.getValue()));
        }
      });
      return copy;
    }
    if (node.isArray()) {
      ArrayNode copy = F.arrayNode();
      node.forEach(e -> copy.add(stripNulls(e)));
      return copy;
    }
    return node;
  }
}

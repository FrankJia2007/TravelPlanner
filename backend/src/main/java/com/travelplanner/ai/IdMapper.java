package com.travelplanner.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.HashMap;
import java.util.Map;

// One instance per invocation. Never share aliases between trips.
final class IdMapper {
  private final Map<String, String> aliases = new HashMap<>();
  private final Map<String, String> originals = new HashMap<>();

  void rewrite(JsonNode node, boolean restore) {
    if (node instanceof ObjectNode obj) {
      replace(obj, "place_id", "P", restore);
      replace(obj, "item_id", "I", restore);
    }
    if (node.isContainerNode()) node.forEach(child -> rewrite(child, restore));
  }

  private void replace(ObjectNode obj, String key, String prefix, boolean restore) {
    if (!obj.hasNonNull(key)) return;
    String value = obj.get(key).asText();
    if (restore) {
      if (!value.startsWith(prefix) || !originals.containsKey(value)) {
        throw new IllegalArgumentException("Unknown " + key);
      }
      obj.put(key, originals.get(value));
    } else {
      String alias =
          aliases.computeIfAbsent(prefix + value, ignored -> prefix + (aliases.size() + 1));
      originals.put(alias, value);
      obj.put(key, alias);
    }
  }
}

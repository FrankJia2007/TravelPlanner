package com.travelplanner.ai;

import com.fasterxml.jackson.databind.node.ObjectNode;

/** Model boundary. IDs in both directions are request-local aliases. */
public interface LlmClient {
  enum Task {
    GENERATE,
    CHAT
  }

  String complete(Task task, ObjectNode input) throws Exception;
}

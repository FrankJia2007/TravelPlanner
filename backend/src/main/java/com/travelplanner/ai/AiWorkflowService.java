package com.travelplanner.ai;

import com.travelplanner.ai.Contracts.*;

public interface AiWorkflowService {
  GenerateOutput generate(GenerateInput input);

  ChatOutput chat(ChatInput input);
}

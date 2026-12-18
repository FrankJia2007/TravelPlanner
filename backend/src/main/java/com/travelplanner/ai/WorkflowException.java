package com.travelplanner.ai;

public class WorkflowException extends RuntimeException {
  public enum Code {
    AI_FAILED,
    AI_TIMEOUT,
    AI_INVALID_OUTPUT
  }

  private final Code code;

  public WorkflowException(Code code, Throwable cause) {
    super(code.name(), cause);
    this.code = code;
  }

  public Code code() {
    return code;
  }
}

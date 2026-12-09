package com.skillbuilder.llm;

/** The agent could not finish its turn: the model failed, refused, ran out of time, or used its limits up. */
public class AgentFailedException extends RuntimeException {

    public AgentFailedException(String message) {
        super(message);
    }

    public AgentFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.skillbuilder.llm;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param apiKey      Anthropic API key, from ANTHROPIC_API_KEY. Empty means every call fails.
 * @param baseUrl     address of the Anthropic API, or empty for the real one. Tests point it at a stand-in.
 * @param model       model of every agent, for example claude-haiku-5-5
 * @param effort      how much the model thinks: low, medium, high, xhigh or max
 * @param turnTimeout the time one agent turn may take, however many model calls it makes
 * @param maxRetries  how many times a failed model call is tried again before the turn fails
 */
@ConfigurationProperties("skillbuilder.llm")
record LlmProperties(
        String apiKey,
        String baseUrl,
        String model,
        String effort,
        Duration turnTimeout,
        int maxRetries) {
}

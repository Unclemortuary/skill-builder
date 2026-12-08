package com.skillbuilder.llm;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/** The client of the Anthropic API. The SDK retries the calls that fail, as many times as the settings say. */
@Configuration
class AnthropicConfig {

    @Bean
    AnthropicClient anthropicClient(LlmProperties properties) {
        AnthropicOkHttpClient.Builder client = AnthropicOkHttpClient.builder()
                .apiKey(properties.apiKey())
                .timeout(properties.turnTimeout())
                .maxRetries(properties.maxRetries());
        if (StringUtils.hasText(properties.baseUrl())) {
            client.baseUrl(properties.baseUrl());
        }
        return client.build();
    }
}

package com.skillbuilder.profile;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** A message of the onboarding chat, as the client sees it. */
@JsonInclude(JsonInclude.Include.NON_NULL)
record ChatMessage(OnboardingMessage.Role role, String text, List<DraftSkill> skills) {
}

package com.skillbuilder.profile;

import org.springframework.data.relational.core.mapping.Table;

/** A message as the table holds it: skills is the JSON of the draft, if the message has one. */
@Table("onboarding_messages")
record OnboardingMessage(Role role, String text, String skills) {

    enum Role {
        USER, AGENT
    }
}

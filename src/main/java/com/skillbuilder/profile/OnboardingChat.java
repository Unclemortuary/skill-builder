package com.skillbuilder.profile;

import org.springframework.data.relational.core.mapping.Table;

/** The chat of one account, without the file itself. */
@Table("onboarding_chats")
record OnboardingChat(Status status, String fileName, Integer filePages) {

    /** OPEN: more messages are welcome. DONE: the agent has sent its closing message. FAILED: the agent stopped. */
    enum Status {
        OPEN, DONE, FAILED
    }
}

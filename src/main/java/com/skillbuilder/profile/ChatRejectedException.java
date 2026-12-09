package com.skillbuilder.profile;

/** A message to the chat that is refused, before anything is stored or sent to the agent. */
class ChatRejectedException extends RuntimeException {

    enum Reason {
        PROFILE_HAS_SKILLS, CHAT_FINISHED, TURN_RUNNING, DAILY_LIMIT_REACHED, NO_MESSAGE, TEXT_TOO_LONG,
        FILE_TOO_LARGE, TOO_MANY_PAGES, SECOND_FILE, NOT_A_PDF
    }

    private final Reason reason;

    ChatRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    Reason reason() {
        return reason;
    }
}

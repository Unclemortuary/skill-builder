package com.skillbuilder.profile;

/** The client left in the middle of a turn, so the turn stops. */
class TurnCancelledException extends RuntimeException {

    TurnCancelledException(Throwable cause) {
        super("The client is gone.", cause);
    }
}

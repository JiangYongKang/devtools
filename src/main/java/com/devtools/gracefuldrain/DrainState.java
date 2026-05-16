package com.devtools.gracefuldrain;

public enum DrainState {
    IDLE,
    STOPPING_NEW_TASKS,
    DRAINING_IN_FLIGHT,
    FORCE_CANCELING,
    COMPLETED,
    FAILED
}

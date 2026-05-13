package com.devtools.oauth2cc;

/**
 * 令牌生命周期状态枚举。
 */
public enum TokenLifecycleState {
    INIT,
    FETCHING,
    CACHED,
    REFRESHING,
    EXPIRED,
    ERROR
}

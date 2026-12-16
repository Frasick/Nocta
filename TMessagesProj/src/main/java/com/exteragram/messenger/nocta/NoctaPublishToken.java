package com.exteragram.messenger.nocta;

/**
 * Built-in publisher token used when the user has not configured one in the VIP panel.
 * The release workflow overwrites TOKEN with the repository variable value, so the
 * value is never committed to the public repository.
 */
final class NoctaPublishToken {

    private static final String TOKEN = "";

    private NoctaPublishToken() {
    }

    static String get() {
        return TOKEN;
    }
}

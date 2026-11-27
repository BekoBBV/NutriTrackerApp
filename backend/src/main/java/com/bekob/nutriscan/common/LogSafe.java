package com.bekob.nutriscan.common;

/**
 * Makes outside text safe to put into a log line (CWE-117, log injection).
 *
 * <p>A food name like "rice\n2026-11-27 ERROR fake entry" would otherwise start a new, forged log
 * line. Control characters become "_", and long text is cut so one request can't flood the log.
 * Use it for anything that comes from a client or an external API (security review, 2026-11-27).
 */
public final class LogSafe {

    static final int MAX_LENGTH = 200;

    private LogSafe() {
    }

    public static String clean(String text) {
        if (text == null) {
            return "null";
        }
        String oneLine = text.replaceAll("\\p{Cntrl}", "_");
        return oneLine.length() <= MAX_LENGTH ? oneLine : oneLine.substring(0, MAX_LENGTH) + "...";
    }
}

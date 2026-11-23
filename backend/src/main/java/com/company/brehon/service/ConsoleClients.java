package com.company.brehon.service;

public final class ConsoleClients {

    private static final String PREFIX = "console_";

    private ConsoleClients() {}

    public static String forApp(String appSlug) {
        return PREFIX + appSlug;
    }
}

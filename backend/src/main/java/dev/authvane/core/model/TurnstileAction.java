package dev.authvane.core.model;

public enum TurnstileAction {
    SIGNUP("signup"),
    REGISTER("register"),
    LOGIN("login"),
    FORGOT_PASSWORD("forgot_password");

    private final String value;

    TurnstileAction(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}

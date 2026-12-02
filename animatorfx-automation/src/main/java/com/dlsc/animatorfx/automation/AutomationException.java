package com.dlsc.animatorfx.automation;

/** A categorized error suitable for automation clients. */
public final class AutomationException extends Exception {

    public enum Category {INVALID_INPUT, INVALID_DOCUMENT, UNSUPPORTED, PERMISSION_DENIED, CONFLICT, APPROVAL_DENIED, RESOURCE_LIMIT, IO}

    private final Category category;
    private final String path;

    public AutomationException(Category category, String message, String path, Throwable cause) {
        super(message, cause);
        this.category = category;
        this.path = path;
    }

    public AutomationException(Category category, String message) {
        this(category, message, null, null);
    }

    public Category category() {
        return category;
    }

    public String path() {
        return path;
    }
}

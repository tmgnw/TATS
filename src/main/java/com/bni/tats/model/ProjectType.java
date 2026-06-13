package com.bni.tats.model;

/** Project platform, à la Katalon. Only WEB is implemented so far. */
public enum ProjectType {
    WEB("Web", true),
    API("API/Web Service", false),
    DESKTOP("Desktop", true),
    MOBILE("Mobile", false);

    private final String label;
    private final boolean available;

    ProjectType(String label, boolean available) {
        this.label = label;
        this.available = available;
    }

    public String label() {
        return label;
    }

    /** Whether this platform's module is implemented (only Web for now). */
    public boolean isAvailable() {
        return available;
    }

    @Override
    public String toString() {
        return label;
    }
}

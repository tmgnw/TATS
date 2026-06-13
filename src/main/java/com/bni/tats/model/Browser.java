package com.bni.tats.model;

/** Browsers the tool can record/play back on. */
public enum Browser {
    CHROME("Chrome"),
    FIREFOX("Firefox"),
    EDGE("Edge"),
    SAFARI("Safari (macOS)"),
    OPERA("Opera"),
    PRISMA_ACCESS("Prisma Access Browser");

    private final String label;

    Browser(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    @Override
    public String toString() {
        return label; // shown directly in the UI dropdown
    }
}

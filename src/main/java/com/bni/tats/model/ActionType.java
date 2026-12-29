package com.bni.tats.model;

/** The kinds of recorded/replayable steps. OPEN/CLICK/SET_TEXT/SELECT are web; the
 *  D_* / LAUNCH_APP actions are desktop (macOS, coordinate-based à la SikuliX). */
public enum ActionType {
    /** Navigate the browser to a URL (value = URL). */
    OPEN,
    /** Click an element located by XPath. */
    CLICK,
    /** Clear and type text into an input/textarea (value = text). */
    SET_TEXT,
    /** Choose an option in a &lt;select&gt; by its value attribute. */
    SELECT,
    /** Confirm a native JS dialog (value = the text it is expected to show). */
    ALERT_ACCEPT,
    /** Cancel a native JS dialog (value = the text it is expected to show). */
    ALERT_DISMISS,

    // ---- Desktop (macOS) ----
    /** Bring a desktop application to the front (value = app name). */
    LAUNCH_APP,
    /** Left-click at screen coordinates (x, y). */
    D_CLICK,
    /** Double left-click at (x, y). */
    D_DOUBLE_CLICK,
    /** Right-click at (x, y). */
    D_RIGHT_CLICK,
    /** Type text (value = text, pasted via clipboard). */
    D_TYPE,
    /** Press a single key (value = key name, e.g. ENTER/TAB/ESCAPE). */
    D_KEY
}

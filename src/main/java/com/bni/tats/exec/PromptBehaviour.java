package com.bni.tats.exec;

/**
 * How a driver should treat a native JS dialog (alert/confirm/prompt) that is open
 * when a command arrives.
 *
 * <p>Leaving the capability unset is deliberately not an option here: the W3C default
 * is "dismiss and notify", so an unset driver silently throws the dialog away before
 * anything can read it.
 */
public enum PromptBehaviour {
    /** Close the dialog and carry on. Used when nothing in the run inspects dialogs. */
    ACCEPT,
    /** Leave the dialog alone, so it can be read and asserted on. */
    IGNORE
}

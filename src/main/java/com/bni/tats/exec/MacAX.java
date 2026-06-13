package com.bni.tats.exec;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;

import java.nio.charset.StandardCharsets;

/**
 * Thin, crash-safe bridge to the macOS Accessibility (AX) API via JNA, used as an
 * "object spy": given a screen point, return the UI element there with its key
 * attributes (role, title, identifier). Everything is guarded — on any failure
 * (no permission, missing framework, bad call) it returns {@code null} and the
 * caller falls back to coordinates. No element-tree walking here (kept minimal).
 */
public final class MacAX {

    private static final int UTF8 = 0x08000100; // kCFStringEncodingUTF8

    private MacAX() {
    }

    /** A captured desktop object (Accessibility element). */
    public static class Element {
        public String role = "";
        public String subrole = "";
        public String title = "";
        public String identifier = "";
        public String value = "";

        /** Short human/locator description, or null if nothing useful was captured. */
        public String describe() {
            if (identifier != null && !identifier.isEmpty()) {
                return "#" + identifier;
            }
            if (role != null && !role.isEmpty()) {
                return role + (title != null && !title.isEmpty() ? " \"" + title + "\"" : "");
            }
            return null;
        }
    }

    private interface CoreFoundation extends Library {
        Pointer CFStringCreateWithCString(Pointer alloc, String cStr, int encoding);

        long CFStringGetLength(Pointer theString);

        boolean CFStringGetCString(Pointer theString, byte[] buffer, long bufferSize, int encoding);

        long CFGetTypeID(Pointer cf);

        long CFStringGetTypeID();

        void CFRelease(Pointer cf);
    }

    private interface AppServices extends Library {
        boolean AXIsProcessTrusted();

        Pointer AXUIElementCreateSystemWide();

        Pointer AXUIElementCreateApplication(int pid);

        int AXUIElementCopyElementAtPosition(Pointer application, float x, float y, PointerByReference element);

        int AXUIElementCopyAttributeValue(Pointer element, Pointer attribute, PointerByReference value);
    }

    private static CoreFoundation cf;
    private static AppServices ax;
    private static boolean tried;
    private static boolean ok;

    private static synchronized void init() {
        if (tried) {
            return;
        }
        tried = true;
        try {
            cf = loadFirst(CoreFoundation.class, "CoreFoundation",
                    "/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation");
            ax = loadFirst(AppServices.class, "ApplicationServices",
                    "/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices");
            ok = cf != null && ax != null;
        } catch (Throwable t) {
            ok = false;
        }
    }

    private static <T extends Library> T loadFirst(Class<T> type, String... names) {
        for (String n : names) {
            try {
                return Native.load(n, type);
            } catch (Throwable ignored) {
                // try next candidate
            }
        }
        return null;
    }

    /** Whether the AX bridge loaded at all (frameworks resolved). */
    public static boolean available() {
        init();
        return ok;
    }

    /** Whether this process has macOS Accessibility permission. */
    public static boolean trusted() {
        init();
        if (!ok) {
            return false;
        }
        try {
            return ax.AXIsProcessTrusted();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * The accessibility element at a screen point, hit-tested INSIDE the given app
     * (by pid). Returns null if the point isn't over that app's UI, or on failure.
     * App-scoped hit-testing routes the query to the target process, so it never
     * touches our own window (no crash) and ignores other apps overlapping the point.
     */
    public static Element elementInApp(int pid, int x, int y) {
        init();
        if (!ok || pid <= 0) {
            return null;
        }
        Pointer app = null;
        Pointer el = null;
        try {
            app = ax.AXUIElementCreateApplication(pid);
            if (app == null) {
                return null;
            }
            PointerByReference ref = new PointerByReference();
            int err = ax.AXUIElementCopyElementAtPosition(app, (float) x, (float) y, ref);
            el = ref.getValue();
            if (err != 0 || el == null) {
                return null;
            }
            return readElement(el);
        } catch (Throwable t) {
            return null;
        } finally {
            release(el);
            release(app);
        }
    }

    /** System-wide hit-test (kept for diagnostics; the recorder uses {@link #elementInApp}). */
    public static Element elementAt(int x, int y) {
        init();
        if (!ok) {
            return null;
        }
        Pointer sys = null;
        Pointer el = null;
        try {
            sys = ax.AXUIElementCreateSystemWide();
            if (sys == null) {
                return null;
            }
            PointerByReference ref = new PointerByReference();
            int err = ax.AXUIElementCopyElementAtPosition(sys, (float) x, (float) y, ref);
            el = ref.getValue();
            if (err != 0 || el == null) {
                return null;
            }
            return readElement(el);
        } catch (Throwable t) {
            return null;
        } finally {
            release(el);
            release(sys);
        }
    }

    private static Element readElement(Pointer el) {
        Element e = new Element();
        e.role = nz(attrString(el, "AXRole"));
        e.subrole = nz(attrString(el, "AXSubrole"));
        e.title = nz(attrString(el, "AXTitle"));
        if (e.title.isEmpty()) {
            e.title = nz(attrString(el, "AXDescription"));
        }
        e.identifier = nz(attrString(el, "AXIdentifier"));
        e.value = nz(attrString(el, "AXValue"));
        return e;
    }

    private static String attrString(Pointer element, String attribute) {
        Pointer attr = null;
        Pointer val = null;
        try {
            attr = cf.CFStringCreateWithCString(null, attribute, UTF8);
            PointerByReference out = new PointerByReference();
            int err = ax.AXUIElementCopyAttributeValue(element, attr, out);
            val = out.getValue();
            if (err != 0 || val == null) {
                return null;
            }
            if (cf.CFGetTypeID(val) != cf.CFStringGetTypeID()) {
                return null; // not a string attribute (e.g. AXValue is a number/AXValue)
            }
            long len = cf.CFStringGetLength(val);
            int bufSize = (int) (len * 4 + 1);
            byte[] buf = new byte[Math.max(bufSize, 8)];
            if (!cf.CFStringGetCString(val, buf, buf.length, UTF8)) {
                return null;
            }
            int n = 0;
            while (n < buf.length && buf[n] != 0) {
                n++;
            }
            return new String(buf, 0, n, StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        } finally {
            release(attr);
            release(val);
        }
    }

    private static void release(Pointer p) {
        try {
            if (p != null && cf != null) {
                cf.CFRelease(p);
            }
        } catch (Throwable ignored) {
            // best effort
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}

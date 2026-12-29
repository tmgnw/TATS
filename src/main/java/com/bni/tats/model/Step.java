package com.bni.tats.model;

/** One recorded action. Plain data holder shared between recorder, UI and codegen.
 *  Web steps use {@code xpath}; desktop steps use {@code x,y} screen coordinates. */
public class Step {
    private ActionType action;
    private String xpath;
    private String value;
    private String label;
    private int x; // desktop: screen X
    private int y; // desktop: screen Y
    private String axRole = "";   // desktop object: Accessibility role (e.g. AXButton)
    private String axTitle = "";  // desktop object: title/description
    private String axId = "";     // desktop object: AXIdentifier (best locator)
    private String promptText;    // ALERT_* on a prompt(): the text to type, else null

    public Step() {
    }

    public Step(ActionType action, String xpath, String value, String label) {
        this.action = action;
        this.xpath = xpath == null ? "" : xpath;
        this.value = value == null ? "" : value;
        this.label = label == null ? "" : label;
    }

    /** Convenience factory for desktop coordinate steps. */
    public static Step desktop(ActionType action, int x, int y, String value, String label) {
        Step s = new Step(action, "", value, label);
        s.x = x;
        s.y = y;
        return s;
    }

    public String getPromptText() {
        return promptText;
    }

    public void setPromptText(String promptText) {
        this.promptText = promptText;
    }

    public int getX() {
        return x;
    }

    public void setX(int x) {
        this.x = x;
    }

    public int getY() {
        return y;
    }

    public void setY(int y) {
        this.y = y;
    }

    public String getAxRole() {
        return axRole == null ? "" : axRole;
    }

    public void setAxRole(String axRole) {
        this.axRole = axRole == null ? "" : axRole;
    }

    public String getAxTitle() {
        return axTitle == null ? "" : axTitle;
    }

    public void setAxTitle(String axTitle) {
        this.axTitle = axTitle == null ? "" : axTitle;
    }

    public String getAxId() {
        return axId == null ? "" : axId;
    }

    public void setAxId(String axId) {
        this.axId = axId == null ? "" : axId;
    }

    public ActionType getAction() {
        return action;
    }

    public void setAction(ActionType action) {
        this.action = action;
    }

    public String getXpath() {
        return xpath;
    }

    public void setXpath(String xpath) {
        this.xpath = xpath == null ? "" : xpath;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value == null ? "" : value;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label == null ? "" : label;
    }

    @Override
    public String toString() {
        return action + " xpath=" + xpath + " value=" + value;
    }
}

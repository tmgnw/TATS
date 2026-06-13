package com.bni.tats.model;

import java.util.ArrayList;
import java.util.List;

/** A named, ordered collection of test case names to run together. */
public class TestSuite {
    private String name;
    private List<String> testCaseNames = new ArrayList<>();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<String> getTestCaseNames() {
        return testCaseNames;
    }

    public void setTestCaseNames(List<String> testCaseNames) {
        this.testCaseNames = testCaseNames == null ? new ArrayList<>() : testCaseNames;
    }
}

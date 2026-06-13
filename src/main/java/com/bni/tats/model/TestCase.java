package com.bni.tats.model;

import java.util.ArrayList;
import java.util.List;

/** A named, saveable test case: recorded steps plus an optional Excel data binding. */
public class TestCase {
    private String name;
    private List<Step> steps = new ArrayList<>();
    private String dataFilePath; // absolute path to an .xlsx/.xls, or null
    private String dataSheet;    // sheet name within the data file, or null = first

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<Step> getSteps() {
        return steps;
    }

    public void setSteps(List<Step> steps) {
        this.steps = steps == null ? new ArrayList<>() : steps;
    }

    public String getDataFilePath() {
        return dataFilePath;
    }

    public void setDataFilePath(String dataFilePath) {
        this.dataFilePath = dataFilePath;
    }

    public String getDataSheet() {
        return dataSheet;
    }

    public void setDataSheet(String dataSheet) {
        this.dataSheet = dataSheet;
    }
}

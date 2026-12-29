package com.bni.tats.model;

import java.util.ArrayList;
import java.util.List;

/** A node in a Postman collection tree: either a folder (with children) or a request. */
public class ApiItem {
    public String name = "";
    public boolean folder;
    public List<ApiItem> children = new ArrayList<>();
    public ApiRequest request; // null when this is a folder

    public static ApiItem folder(String name) {
        ApiItem i = new ApiItem();
        i.name = name;
        i.folder = true;
        return i;
    }

    public static ApiItem request(String name, ApiRequest req) {
        ApiItem i = new ApiItem();
        i.name = name;
        i.request = req;
        return i;
    }

    @Override
    public String toString() {
        return folder ? name : (request != null ? request.method + "  " + name : name);
    }
}

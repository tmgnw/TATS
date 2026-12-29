package com.bni.tats.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A single HTTP request parsed from a Postman collection. */
public class ApiRequest {
    public String method = "GET";
    public String url = "";
    public List<String[]> headers = new ArrayList<>(); // each: [key, value]
    public String body = "";
    public String bodyMode = "";      // none / raw / urlencoded / formdata / graphql / binary
    public String rawLanguage = "";   // for raw: text / json / javascript / html / xml

    // Postman Authorization (applied at send time): type = "" | bearer | basic | apikey
    public String authType = "";
    public Map<String, String> authParams = new LinkedHashMap<>();

    // Postman scripts (shown for reference; NOT executed)
    public String preRequestScript = "";
    public String testScript = "";
}

package com.bni.tats.model;

/** A saved API test case: a single named HTTP request (à la a saved Postman request). */
public class ApiTestCase {
    private String name;
    private ApiRequest request = new ApiRequest();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ApiRequest getRequest() {
        return request;
    }

    public void setRequest(ApiRequest request) {
        this.request = request == null ? new ApiRequest() : request;
    }
}

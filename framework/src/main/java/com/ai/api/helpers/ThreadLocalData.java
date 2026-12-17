package com.ai.api.helpers;

import java.util.LinkedHashMap;

public class ThreadLocalData {
    static LinkedHashMap<String, Object> listResponse = new LinkedHashMap<>();

    private static final ThreadLocal<LinkedHashMap<String, Object>> dataMap =
            ThreadLocal.withInitial(() -> new LinkedHashMap<>());

    public static void setValue(String key, Object value) {
        dataMap.get().put(key, value);
        listResponse.put(key, value);
    }

    public static Object getValue(String key) {
        return dataMap.get().get(key);
    }

    public static void printValues() {
        System.out.println(listResponse);
    }

    private static ThreadLocal<String> endPoint = ThreadLocal.withInitial(() -> null);

    public static void setEndPoint(String apiEndPoint) {
        endPoint.set(apiEndPoint);
    }

    public static String getEndPoint() {
        return endPoint.get();
    }
}
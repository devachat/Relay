package com.relay.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * Shared Gson serialization utilities.
 */
public final class JsonUtils {

    private static final Gson GSON = new GsonBuilder().create();

    private JsonUtils() {
    }

    public static String toJson(Object src) {
        return GSON.toJson(src);
    }

    public static <T> T fromJson(String json, Class<T> classOfT) {
        return GSON.fromJson(json, classOfT);
    }
}

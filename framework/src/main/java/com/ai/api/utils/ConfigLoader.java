package com.ai.api.utils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class ConfigLoader {

    private static ConfigLoader manager;
    public static final Properties prop = new Properties();

    private ConfigLoader() throws IOException {
        try (InputStream inputStream = ConfigLoader.class.getClassLoader().getResourceAsStream("config.properties")) {
            if (inputStream == null) {
                throw new IOException("config.properties not found on classpath");
            }
            prop.load(inputStream);
        }
    }

    public static ConfigLoader getInstance() {
        if (manager == null) {
            synchronized (ConfigLoader.class) {
                if (manager == null) {
                    try {
                        manager = new ConfigLoader();
                    } catch (IOException e) {
                        throw new RuntimeException("Failed to load config.properties", e);
                    }
                }
            }
        }
        return manager;
    }

    public String getString(String key) {
        String sysVal = System.getProperty(key);
        if (sysVal != null && !sysVal.trim().isEmpty()) {
            return sysVal.trim();
        }
        String envVal = System.getenv(key);
        if (envVal != null && !envVal.trim().isEmpty()) {
            return envVal.trim();
        }
        String propVal = prop.getProperty(key);
        return propVal != null ? propVal.trim() : null;
    }

    public String getString(String key, String defaultValue) {
        String val = getString(key);
        return (val == null || val.isEmpty()) ? defaultValue : val;
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String val = getString(key);
        return (val == null || val.isEmpty()) ? defaultValue : Boolean.parseBoolean(val);
    }

    public int getInt(String key, int defaultValue) {
        String val = getString(key);
        if (val == null || val.isEmpty()) return defaultValue;
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public double getDouble(String key, double defaultValue) {
        String val = getString(key);
        if (val == null || val.isEmpty()) return defaultValue;
        try {
            return Double.parseDouble(val);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}

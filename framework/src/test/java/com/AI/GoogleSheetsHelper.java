package com.AI;

import com.ai.api.helpers.GcpAuthHelper;
import com.ai.api.utils.ConfigLoader;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.sheets.v4.Sheets;
import com.google.api.services.sheets.v4.SheetsScopes;
import com.google.api.services.sheets.v4.model.BatchUpdateValuesRequest;
import com.google.api.services.sheets.v4.model.ValueRange;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class GoogleSheetsHelper {
    private static volatile Sheets service;
    private static final String APPLICATION_NAME =
            ConfigLoader.getInstance().getString("google.sheet.application.name", "AI-API-Automation");
    private static final JsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();

    public static final String SPREADSHEET_ID = ConfigLoader.getInstance().getString("excelSheet");

    public static final String[] SHEET_HEADERS = {
            "Test_Case_Name", "testCaseDescription", "Description", "baseurl", "url", "httpMethod",
            "test group name", "Validations", "Validation_Name", "headers",
            "toPrint", "nameToPrint", "whichKeys"
    };

    private static volatile Map<String, Map<String, String>> testDataCache = null;

    private static synchronized Sheets getSheetsService() throws IOException, GeneralSecurityException {
        if (service != null) {
            return service;
        }
        NetHttpTransport httpTransport = GoogleNetHttpTransport.newTrustedTransport();
        GoogleCredentials credentials = GcpAuthHelper.getScopedCredentials(
                Collections.singletonList(SheetsScopes.SPREADSHEETS)
        );
        service = new Sheets.Builder(httpTransport, JSON_FACTORY, new HttpCredentialsAdapter(credentials))
                .setApplicationName(APPLICATION_NAME)
                .build();
        return service;
    }

    public static List<String> getSheetsToRun(String spreadsheetId, String controllingSheetName)
            throws IOException, GeneralSecurityException {
        Sheets sheets = getSheetsService();
        ValueRange response = sheets.spreadsheets().values().get(spreadsheetId, controllingSheetName + "!A2:A").execute();

        List<List<Object>> values = response.getValues();
        if (values == null || values.isEmpty()) {
            return Collections.emptyList();
        }

        return values.stream()
                .filter(row -> row != null && !row.isEmpty() && row.get(0) != null)
                .map(row -> row.get(0).toString().trim())
                .filter(name -> !name.isEmpty())
                .collect(Collectors.toList());
    }

    public static List<Map<String, String>> readAllTestCasesFromSheets(String spreadsheetId, String controllingSheetName)
            throws IOException, GeneralSecurityException {
        List<String> sheetsToRun = getSheetsToRun(spreadsheetId, controllingSheetName);
        List<Map<String, String>> allTestCases = new ArrayList<>();

        for (String sheetName : sheetsToRun) {
            List<Map<String, String>> testCases = readSheetDataPerSheet(spreadsheetId, sheetName + "!A:Z", sheetName);
            allTestCases.addAll(testCases);
        }

        System.out.println("Loaded " + allTestCases.size() + " test cases from " + sheetsToRun);
        return allTestCases;
    }

    public static List<Map<String, String>> readSheetDataPerSheet(String spreadsheetId, String range, String sheetName)
            throws IOException, GeneralSecurityException {
        Sheets sheets = getSheetsService();
        ValueRange response = sheets.spreadsheets().values().get(spreadsheetId, range).execute();

        List<List<Object>> values = response.getValues();
        List<Map<String, String>> results = new ArrayList<>();

        if (values == null || values.size() < 2) {
            return results;
        }

        List<String> headers = values.get(0).stream().map(o -> o.toString().trim()).collect(Collectors.toList());
        Map<String, String> currentTestCaseMap = null;

        for (int i = 1; i < values.size(); i++) {
            List<Object> row = values.get(i);
            boolean hasTestCaseName = (row != null && !row.isEmpty() && row.get(0) != null
                    && !row.get(0).toString().trim().isEmpty());

            if (hasTestCaseName) {
                if (currentTestCaseMap != null) {
                    results.add(currentTestCaseMap);
                }
                currentTestCaseMap = new LinkedHashMap<>();
                for (String header : headers) {
                    currentTestCaseMap.put(header, "");
                }
                currentTestCaseMap.put("sheetName", sheetName);
            }
            if (currentTestCaseMap == null) {
                continue;
            }

            for (int j = 0; j < headers.size(); j++) {
                String header = headers.get(j);
                String cellValue = (row != null && j < row.size() && row.get(j) != null)
                        ? row.get(j).toString().trim()
                        : "";

                if (header.equalsIgnoreCase("Validations") || header.equalsIgnoreCase("Validation_Name")) {
                    String existingValue = currentTestCaseMap.getOrDefault(header, "");
                    if (!cellValue.isEmpty()) {
                        currentTestCaseMap.put(header,
                                existingValue.isEmpty() ? cellValue : existingValue + "\n" + cellValue);
                    }
                } else if (hasTestCaseName) {
                    currentTestCaseMap.put(header, cellValue);
                }
            }
        }

        if (currentTestCaseMap != null) {
            results.add(currentTestCaseMap);
        }

        return results;
    }

    private static int findRowIndexForKey(List<List<Object>> sheetData, String testCaseNameToFind, String keyNameToFind) {
        if (sheetData == null) {
            return -1;
        }
        for (int i = 0; i < sheetData.size(); i++) {
            List<Object> row = sheetData.get(i);
            if (row != null && row.size() >= 2 && row.get(0) != null && row.get(1) != null) {
                if (testCaseNameToFind.equals(row.get(0).toString().trim())
                        && keyNameToFind.equals(row.get(1).toString().trim())) {
                    return i + 1;
                }
            }
        }
        return -1;
    }

    public static synchronized void upsertData(String spreadsheetId, String sheetName, List<List<Object>> dataToUpsert)
            throws IOException, GeneralSecurityException {
        if (dataToUpsert == null || dataToUpsert.isEmpty()) {
            return;
        }
        Sheets sheets = getSheetsService();

        ValueRange currentRange = sheets.spreadsheets().values().get(spreadsheetId, sheetName + "!A:C").execute();
        List<List<Object>> currentSheetData = currentRange.getValues();
        if (currentSheetData == null) {
            currentSheetData = new ArrayList<>();
        }

        List<ValueRange> updates = new ArrayList<>();
        List<List<Object>> appends = new ArrayList<>();

        for (List<Object> newRow : dataToUpsert) {
            if (newRow == null || newRow.size() < 3) {
                continue;
            }
            String testCaseName = String.valueOf(newRow.get(0)).trim();
            String keyName = String.valueOf(newRow.get(1)).trim();
            String value = String.valueOf(newRow.get(2));

            if (testDataCache != null) {
                testDataCache.computeIfAbsent(testCaseName, k -> new ConcurrentHashMap<>()).put(keyName, value);
            }

            int rowIdx = findRowIndexForKey(currentSheetData, testCaseName, keyName);
            if (rowIdx != -1) {
                updates.add(new ValueRange()
                        .setRange(String.format("%s!A%d:C%d", sheetName, rowIdx, rowIdx))
                        .setValues(Collections.singletonList(newRow)));
            } else {
                appends.add(newRow);
            }
        }

        if (!updates.isEmpty()) {
            BatchUpdateValuesRequest req = new BatchUpdateValuesRequest()
                    .setValueInputOption("USER_ENTERED")
                    .setData(updates);
            sheets.spreadsheets().values().batchUpdate(spreadsheetId, req).execute();
        }

        if (!appends.isEmpty()) {
            sheets.spreadsheets().values()
                    .append(spreadsheetId, sheetName + "!A1", new ValueRange().setValues(appends))
                    .setValueInputOption("USER_ENTERED")
                    .setInsertDataOption("INSERT_ROWS")
                    .execute();
        }
    }

    public static synchronized void upsertDataNew(String spreadsheetId, String sheetName,
                                                  List<List<Object>> rowsToWrite, List<Object> headerColumns)
            throws IOException, GeneralSecurityException {
        Sheets sheets = getSheetsService();

        List<List<Object>> existingData = sheets.spreadsheets().values()
                .get(spreadsheetId, sheetName)
                .execute()
                .getValues();

        if (existingData == null || existingData.isEmpty()) {
            List<List<Object>> fullData = new ArrayList<>();
            fullData.add(headerColumns);
            fullData.addAll(rowsToWrite);
            sheets.spreadsheets().values()
                    .update(spreadsheetId, sheetName + "!A1", new ValueRange().setValues(fullData))
                    .setValueInputOption("RAW")
                    .execute();
            return;
        }

        Map<String, Integer> existingKeyRowMap = new HashMap<>();
        for (int i = 1; i < existingData.size(); i++) {
            List<Object> row = existingData.get(i);
            if (row != null && !row.isEmpty() && row.get(0) != null) {
                existingKeyRowMap.put(row.get(0).toString(), i + 1);
            }
        }

        for (List<Object> newRow : rowsToWrite) {
            String key = newRow.get(0).toString();
            ValueRange body = new ValueRange().setValues(Collections.singletonList(newRow));
            if (existingKeyRowMap.containsKey(key)) {
                sheets.spreadsheets().values()
                        .update(spreadsheetId, sheetName + "!A" + existingKeyRowMap.get(key), body)
                        .setValueInputOption("RAW")
                        .execute();
            } else {
                sheets.spreadsheets().values()
                        .append(spreadsheetId, sheetName + "!A1", body)
                        .setValueInputOption("RAW")
                        .setInsertDataOption("INSERT_ROWS")
                        .execute();
            }
        }
    }

    public static List<List<Object>> readSheetData(String spreadsheetId, String range)
            throws IOException, GeneralSecurityException {
        Sheets sheets = getSheetsService();
        List<List<Object>> values = sheets.spreadsheets().values().get(spreadsheetId, range).execute().getValues();
        return values != null ? values : Collections.emptyList();
    }

    public static synchronized Map<String, String> getValuesFromTestDataSheet(
            String spreadsheetId, String targetSheetName, String testCaseNameToFetch)
            throws IOException, GeneralSecurityException {
        if (testCaseNameToFetch == null || testCaseNameToFetch.trim().isEmpty()) {
            return Collections.emptyMap();
        }

        if (testDataCache == null) {
            testDataCache = new ConcurrentHashMap<>();
            try {
                Sheets sheets = getSheetsService();
                List<List<Object>> sheetValues = sheets.spreadsheets().values()
                        .get(spreadsheetId, targetSheetName + "!A:C")
                        .execute()
                        .getValues();
                if (sheetValues != null) {
                    for (List<Object> row : sheetValues) {
                        if (row != null && row.size() >= 3 && row.get(0) != null && row.get(1) != null && row.get(2) != null) {
                            testDataCache
                                    .computeIfAbsent(row.get(0).toString().trim(), k -> new ConcurrentHashMap<>())
                                    .put(row.get(1).toString().trim(), row.get(2).toString());
                        }
                    }
                }
            } catch (Exception ignored) {
                // TestData tab is optional
            }
        }

        Map<String, String> found = testDataCache.get(testCaseNameToFetch.trim());
        return found != null ? new HashMap<>(found) : Collections.emptyMap();
    }
}

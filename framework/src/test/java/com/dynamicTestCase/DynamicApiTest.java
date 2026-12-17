package com.dynamicTestCase;

import authentication.Auth;
import com.AI.AskGemini;
import com.AI.GoogleSheetsHelper;
import com.aventstack.extentreports.Status;
import com.ai.api.helpers.HelperMethods;
import com.ai.api.utils.ConfigLoader;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.json.JSONObject;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.stream.Collectors;

import static com.AI.AskGemini.getCost;
import static com.AI.GoogleSheetsHelper.*;
import static com.AI.utilityClass.*;
import static com.ai.api.helpers.ThreadLocalData.setEndPoint;

public class DynamicApiTest extends Auth {

    private static final ThreadLocal<Response> responseThreadLocal = new ThreadLocal<>();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static List<Map<String, String>> allSheetData = null;
    private static boolean sheetDataLoaded = false;

    private static String firstGeneratedPayload = null;
    private static String lastSheetName = null;

    private synchronized static void loadAndPrepareSheetData() throws GeneralSecurityException, IOException {
        if (!sheetDataLoaded) {
            String controllingSheet = ConfigLoader.getInstance().getString("controllingSheetName", "SheetsToRun");
            allSheetData = readAllTestCasesFromSheets(SPREADSHEET_ID, controllingSheet);

            if (allSheetData == null || allSheetData.isEmpty()) {
                throw new RuntimeException("No test cases found in Google Sheet. Check 'excelSheet' and '" + controllingSheet + "'.");
            }
            sheetDataLoaded = true;
        }
    }

    @BeforeClass(alwaysRun = true)
    public void classLevelSetup() throws Exception {
        loadAndPrepareSheetData();
        if (ConfigLoader.getInstance().getBoolean("auth.enabled", false)) {
            Auth.getAccessToken();
        }
    }

    @DataProvider(name = "apiTestDataFromSheet")
    public Object[][] getApiTestData() throws Exception {
        if (!sheetDataLoaded) {
            loadAndPrepareSheetData();
        }

        String groupsProp = System.getProperty("groups", "");
        Set<String> selectedGroups = Arrays.stream(groupsProp.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.equalsIgnoreCase("ai"))
                .map(String::toLowerCase)
                .collect(Collectors.toSet());

        List<Object[]> filteredData = new ArrayList<>();
        for (Map<String, String> row : allSheetData) {
            String testGroup = row.getOrDefault("test group name", "").trim();
            if (selectedGroups.isEmpty() || selectedGroups.contains(testGroup.toLowerCase())) {
                List<String> validations = splitLines(row.get("Validations"));
                List<String> validationNames = splitLines(row.get("Validation_Name"));
                String httpMethod = row.getOrDefault("httpMethod", "POST").trim();
                if (httpMethod.isEmpty()) {
                    httpMethod = "POST";
                }

                filteredData.add(new Object[]{
                        row.get("Test_Case_Name"),
                        row.get("testCaseDescription"),
                        row.get("Description"),
                        row.get("baseurl"),
                        row.get("url"),
                        httpMethod,
                        testGroup,
                        validations,
                        validationNames,
                        row.get("headers"),
                        row.get("sheetName"),
                        row.get("toPrint"),
                        row.get("nameToPrint"),
                        row.get("whichKeys")
                });
            }
        }
        return filteredData.toArray(new Object[0][]);
    }

    @AfterClass(alwaysRun = true)
    public static void afterClass() {
        getCost();
        AskGemini.closeClient();
    }

    private List<String> splitLines(String multiline) {
        if (multiline == null || multiline.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.stream(multiline.split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    private boolean isValidJsonObject(String text) {
        if (text == null) return false;
        String trimmed = text.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return false;
        try {
            OBJECT_MAPPER.readTree(trimmed);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String truncateForAi(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars) + "\n...[truncated]";
    }

    @Test(dataProvider = "apiTestDataFromSheet", groups = "ai")
    public void runApiTestFromSheet(
            String testCaseName,
            String testCaseDescription,
            String description,
            String baseurl,
            String url,
            String httpMethod,
            String testGroup,
            List<String> validations,
            List<String> validationNames,
            String headers,
            String currentSheetName,
            String toPrint,
            String nameToPrint,
            String whichKeys
    ) throws Exception {
        ConfigLoader cfg = ConfigLoader.getInstance();
        String testDataSheet = cfg.getString("testDataSheetName", "TestData");
        boolean skipAiPayloadIfJson = cfg.getBoolean("ai.skipPayloadGenerationIfValidJson", true);
        int maxResponseChars = cfg.getInt("ai.maxResponseChars", 8000);

        onTestCreate(testCaseName, testCaseDescription, new String[]{testGroup});
        System.out.println("\nRunning: " + testCaseName + " [" + httpMethod + "]");
        setEndPoint(baseurl);
        RestAssured.useRelaxedHTTPSValidation();

        Map<String, String> headersMap = parseHeaders(headers);
        String fullApiUrl = (baseurl != null ? baseurl : "") + (url != null ? url : "");

        Map<String, String> preloadedData = Collections.emptyMap();
        try {
            preloadedData = GoogleSheetsHelper.getValuesFromTestDataSheet(SPREADSHEET_ID, testDataSheet, testCaseName);
        } catch (Exception e) {
            OnTestLog(Status.WARNING, "Could not fetch TestData for " + testCaseName + ": " + e.getMessage());
        }

        if (lastSheetName == null || !lastSheetName.equals(currentSheetName)) {
            firstGeneratedPayload = null;
            lastSheetName = currentSheetName;
        }

        String requestPayload = "";
        boolean needsBody = !httpMethod.equalsIgnoreCase("GET") && !httpMethod.equalsIgnoreCase("DELETE");

        if (needsBody && description != null && !description.trim().isEmpty()) {
            if (skipAiPayloadIfJson && preloadedData.isEmpty() && isValidJsonObject(description)) {
                requestPayload = description.trim();
                if (firstGeneratedPayload == null) {
                    firstGeneratedPayload = requestPayload;
                }
            } else {
                String effectiveDescription = description;
                if (!preloadedData.isEmpty()) {
                    StringBuilder ctx = new StringBuilder("Use these predefined values where applicable: {");
                    List<String> pairs = new ArrayList<>();
                    for (Map.Entry<String, String> entry : preloadedData.entrySet()) {
                        pairs.add("\"" + entry.getKey() + "\": \"" + entry.getValue() + "\"");
                    }
                    ctx.append(String.join(", ", pairs)).append("}.\n");
                    effectiveDescription = ctx + description;
                }

                if (firstGeneratedPayload == null) {
                    firstGeneratedPayload = AskGemini.askGeminiDynamic(effectiveDescription);
                    requestPayload = firstGeneratedPayload;
                } else {
                    String subsequentPrompt = "Base JSON payload:\n" + firstGeneratedPayload
                            + "\n\nModify according to:\n" + effectiveDescription;
                    requestPayload = AskGemini.askGeminiDynamic(subsequentPrompt);
                }

                if (requestPayload == null || requestPayload.isEmpty()) {
                    String errorMsg = "Failed to generate payload from Gemini for: " + testCaseName;
                    OnTestLog(Status.FAIL, errorMsg);
                    Assert.fail(errorMsg);
                }
            }
        }

        OnTestLog(Status.INFO, "Method: " + httpMethod + "\nURL: " + fullApiUrl + "\nPayload: " + requestPayload);

        String bearerToken = cfg.getBoolean("auth.enabled", false) ? Auth.getAccessToken() : null;
        Response apiResponse = HelperMethods.sendRequestDynamic(
                httpMethod, fullApiUrl, headersMap, String.valueOf(ContentType.JSON), requestPayload, bearerToken, testCaseName
        );
        responseThreadLocal.set(apiResponse);

        String actualResponse = apiResponse.asPrettyString();
        String statusCode = String.valueOf(apiResponse.getStatusCode());
        String responseForAi = truncateForAi(actualResponse, maxResponseChars);

        OnTestLog(Status.INFO, "Status Code: " + statusCode);
        OnTestLog(Status.INFO, "Response Body: " + responseForAi);

        if (Boolean.parseBoolean(toPrint) && whichKeys != null && !whichKeys.trim().isEmpty()) {
            List<String> keysToExtract = Arrays.stream(whichKeys.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toList());

            if (!keysToExtract.isEmpty()) {
                extractAndSaveKeys(responseForAi, keysToExtract, nameToPrint, testDataSheet);
            }
        }

        List<String> cleanValidations = validations.stream().map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
        if (cleanValidations.isEmpty()) {
            int code = apiResponse.getStatusCode();
            boolean ok = code >= 200 && code < 300;
            OnTestLog(ok ? Status.PASS : Status.FAIL, "Checked HTTP 2xx: " + code);
            Assert.assertTrue(ok, testCaseName + ": expected 2xx status code, got " + code);
            return;
        }

        Map<String, List<String>> testDataMap = new HashMap<>();
        testDataMap.put("Validations", cleanValidations);
        testDataMap.put("Validation_Name", validationNames.stream().map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList()));

        String validationPrompt = formatTestDataDynamic(responseForAi, statusCode, testDataMap);
        String answer = AskGemini.askGeminiDynamic(validationPrompt);
        OnTestLog(Status.INFO, "Validations: " + answer);

        boolean validationPassed = isAllTrueDynamic(answer);
        if (validationPassed) {
            OnTestLog(Status.PASS, testCaseName + ": validation passed.");
        } else {
            OnTestLog(Status.FAIL, testCaseName + ": validation failed. Answer: " + answer);
        }
        Assert.assertTrue(validationPassed, testCaseName + ": validation failed.");
    }

    private void extractAndSaveKeys(String responseForAi, List<String> keysToExtract, String targetTestCaseName, String testDataSheet) {
        String extractionPrompt = "Extract these keys from the JSON response below: "
                + String.join(", ", keysToExtract)
                + ".\nReturn a flat JSON object with each requested key. Use \"NOT_FOUND\" if missing.\n\nResponse:\n"
                + responseForAi;

        try {
            String geminiExtractionResponse = AskGemini.askGeminiDynamic(extractionPrompt);
            String cleanJson = extractJsonFromString(geminiExtractionResponse);
            if (cleanJson == null) {
                System.err.println("Could not parse extraction JSON: " + geminiExtractionResponse);
                return;
            }
            JSONObject extractedJson = new JSONObject(cleanJson);
            List<List<Object>> rowsToWrite = new ArrayList<>();
            for (String key : keysToExtract) {
                String valueString = extractedJson.has(key)
                        ? (extractedJson.isNull(key) ? "null" : extractedJson.get(key).toString())
                        : "NOT_FOUND";
                rowsToWrite.add(Arrays.asList(targetTestCaseName, key, valueString));
            }
            if (!rowsToWrite.isEmpty()) {
                GoogleSheetsHelper.upsertData(SPREADSHEET_ID, testDataSheet, rowsToWrite);
            }
        } catch (Exception e) {
            System.err.println("Error extracting keys " + keysToExtract + ": " + e.getMessage());
        }
    }
}
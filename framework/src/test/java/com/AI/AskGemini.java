package com.AI;

import com.ai.api.helpers.GcpAuthHelper;
import com.ai.api.utils.ConfigLoader;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.vertexai.VertexAI;
import com.google.cloud.vertexai.api.GenerateContentResponse;
import com.google.cloud.vertexai.api.GenerationConfig;
import com.google.cloud.vertexai.generativeai.GenerativeModel;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.AI.GoogleSheetsHelper.readSheetData;
import static com.ai.api.helpers.HelperMethods.getcurrentTime;

public class AskGemini {
    private static final AtomicInteger callCount = new AtomicInteger(0);
    private static final AtomicInteger totalInputTokens = new AtomicInteger(0);
    private static final AtomicInteger totalOutputTokens = new AtomicInteger(0);
    private static volatile double totalEstimatedCost = 0.0;

    private static volatile VertexAI vertexAiClient;
    private static volatile GenerativeModel generativeModel;

    private static volatile boolean pricingLoaded = false;
    private static volatile double inputPricePer1k;
    private static volatile double outputPricePer1k;

    private static synchronized GenerativeModel getModel() throws IOException {
        if (generativeModel != null) {
            return generativeModel;
        }
        ConfigLoader cfg = ConfigLoader.getInstance();
        String projectId = GcpAuthHelper.resolveProjectId();
        String region = cfg.getString("googleCloudRegion", "us-central1");
        String modelName = cfg.getString("geminiModel", "gemini-2.0-flash-lite");
        float temperature = (float) cfg.getDouble("gemini.temperature", 0.1);
        int maxOutputTokens = cfg.getInt("gemini.maxOutputTokens", 1024);

        GoogleCredentials credentials = GcpAuthHelper.getScopedCredentials(
                Collections.singletonList("https://www.googleapis.com/auth/cloud-platform")
        );

        vertexAiClient = new VertexAI.Builder()
                .setProjectId(projectId)
                .setLocation(region)
                .setCredentials(credentials)
                .build();

        GenerationConfig generationConfig = GenerationConfig.newBuilder()
                .setTemperature(temperature)
                .setMaxOutputTokens(maxOutputTokens)
                .setResponseMimeType("application/json")
                .build();

        generativeModel = new GenerativeModel(modelName, vertexAiClient)
                .withGenerationConfig(generationConfig);

        return generativeModel;
    }

    private static synchronized void loadPricingOnce() {
        if (pricingLoaded) {
            return;
        }
        ConfigLoader cfg = ConfigLoader.getInstance();
        inputPricePer1k = cfg.getDouble("gemini.input.price.per.1k", 0.000075);
        outputPricePer1k = cfg.getDouble("gemini.output.price.per.1k", 0.00030);

        String spreadsheetId = cfg.getString("excelSheet");
        if (spreadsheetId != null && !spreadsheetId.isEmpty() && !spreadsheetId.startsWith("YOUR_")) {
            try {
                List<List<Object>> priceRow = readSheetData(spreadsheetId, "SheetLink!B2:C2");
                if (!priceRow.isEmpty() && priceRow.get(0).size() >= 2) {
                    inputPricePer1k = Double.parseDouble(priceRow.get(0).get(0).toString().trim());
                    outputPricePer1k = Double.parseDouble(priceRow.get(0).get(1).toString().trim());
                }
            } catch (Exception ignored) {
                // SheetLink tab is optional; fall back to config.properties defaults
            }
        }
        pricingLoaded = true;
    }

    public static String askGeminiDynamic(String promptText) throws Exception {
        loadPricingOnce();
        GenerativeModel model = getModel();

        String prompt = "Return ONLY a single valid JSON object. No markdown, no commentary.\n" + promptText;

        GenerateContentResponse response = model.generateContent(prompt);
        callCount.incrementAndGet();

        String rawText = response.getCandidates(0).getContent().getParts(0).getText();
        String parsedResponse = rawText
                .replaceAll("(?i)^```json\\s*|\\s*```$", "")
                .trim();

        if (parsedResponse.startsWith("[") && parsedResponse.endsWith("]")) {
            parsedResponse = parsedResponse.substring(1, parsedResponse.length() - 1).trim();
        }

        int inTokens;
        int outTokens;
        if (response.hasUsageMetadata()) {
            inTokens = response.getUsageMetadata().getPromptTokenCount();
            outTokens = response.getUsageMetadata().getCandidatesTokenCount();
        } else {
            inTokens = prompt.length() / 4;
            outTokens = rawText.length() / 4;
        }

        double requestCost = (inTokens / 1000.0) * inputPricePer1k + (outTokens / 1000.0) * outputPricePer1k;
        synchronized (AskGemini.class) {
            totalEstimatedCost += requestCost;
        }
        totalInputTokens.addAndGet(inTokens);
        totalOutputTokens.addAndGet(outTokens);

        System.out.printf("Gemini call #%d | in=%d out=%d | cost=$%.6f%n",
                getGeminiCallCount(), inTokens, outTokens, requestCost);
        return parsedResponse;
    }

    public static synchronized void closeClient() {
        if (vertexAiClient != null) {
            vertexAiClient.close();
            vertexAiClient = null;
            generativeModel = null;
        }
    }

    public static double getTotalEstimatedCost() {
        return totalEstimatedCost;
    }

    public static int getTotalOutputTextTokenCount() {
        return totalOutputTokens.get();
    }

    public static int getGeminiCallCount() {
        return callCount.get();
    }

    public static int getPromptTextTokenCount() {
        return totalInputTokens.get();
    }

    public static void getCost() {
        System.out.printf("AI usage summary -> calls=%d, in=%d, out=%d, estCost=$%.6f%n",
                getGeminiCallCount(), getPromptTextTokenCount(), getTotalOutputTextTokenCount(), getTotalEstimatedCost());

        if (getGeminiCallCount() == 0) {
            return;
        }

        String spreadsheetId = ConfigLoader.getInstance().getString("excelSheet");
        String costSheet = ConfigLoader.getInstance().getString("costSheetName", "CostEstimate");
        List<Object> headers = Arrays.asList(
                "TimeStamp", "totalGeminiCallCount", "totalEstimateCost", "totalInputTokenCount", "totalOutputTokenCount"
        );
        List<List<Object>> data = Collections.singletonList(
                Arrays.asList(getcurrentTime(), getGeminiCallCount(), getTotalEstimatedCost(),
                        getPromptTextTokenCount(), getTotalOutputTextTokenCount())
        );

        try {
            GoogleSheetsHelper.upsertDataNew(spreadsheetId, costSheet, data, headers);
        } catch (Exception e) {
            System.err.println("Could not update '" + costSheet + "' tab: " + e.getMessage());
        }
    }
}

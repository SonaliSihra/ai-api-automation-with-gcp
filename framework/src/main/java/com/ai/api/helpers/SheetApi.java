package com.ai.api.helpers;

import com.google.api.client.googleapis.compute.ComputeCredential;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.services.sheets.v4.Sheets;
import com.google.api.services.sheets.v4.SheetsScopes;
import com.google.api.services.sheets.v4.model.ValueRange;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import org.testng.Assert;
import com.ai.api.utils.ConfigLoader;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.stream.Collectors;



public class SheetApi {
    private static final String APPLICATION_NAME = "AI automation";
    private static final JsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();
    static GoogleCredentials credentials;

    /**
     * Creates an authorized Credential object.
     *
     * @return An authorized Credential object.
     * @throws IOException If the credentials.json file cannot be found.
     */
    public static ComputeCredential getCredentials()
            throws IOException, GeneralSecurityException {
        NetHttpTransport transport = GoogleNetHttpTransport.newTrustedTransport();
        GsonFactory jsonFactory = GsonFactory.getDefaultInstance();
        ComputeCredential.Builder builder = new ComputeCredential.Builder(transport, jsonFactory);
        GenericUrl url = builder.getTokenServerUrl().clone().set("scopes", "https://www.googleapis.com/auth/spreadsheets");

        return builder.setTokenServerUrl(url).build();

    }

    private static GoogleCredentials getCredentialsLocal()
            throws IOException {
        credentials = GoogleCredentials.getApplicationDefault().createScoped(SheetsScopes.all());
        return credentials;
    }

    public static List<Object> CreateSheet(String spreadsheetId, String range) throws IOException, GeneralSecurityException {
        // Build a new authorized API client service.
        System.out.println("RANGE:--->" + range);
        final NetHttpTransport HTTP_TRANSPORT = GoogleNetHttpTransport.newTrustedTransport();
        List<Object> row = null;
        Sheets service;
        try {
            if (Objects.equals(System.getenv("Config"), "Local") && credentials == null) {
                GoogleCredentials LocalCredentials = getCredentialsLocal();
                service = new Sheets.Builder(HTTP_TRANSPORT, JSON_FACTORY, new HttpCredentialsAdapter(LocalCredentials))
                        .setApplicationName(APPLICATION_NAME)
                        .build();
            } else if (Objects.equals(System.getenv("Config"), "Local")) {
                GoogleCredentials LocalCredentials = getCredentialsLocal();
                service = new Sheets.Builder(HTTP_TRANSPORT, JSON_FACTORY, new HttpCredentialsAdapter(LocalCredentials))
                        .setApplicationName(APPLICATION_NAME)
                        .build();
            } else {
                ComputeCredential credential = getCredentials();
                service = new Sheets.Builder(HTTP_TRANSPORT, JSON_FACTORY, credential)
                        .setApplicationName(APPLICATION_NAME)
                        .build();
            }
            ValueRange response = service.spreadsheets().values()
                    .get(spreadsheetId, range)
                    .execute();
            Log.info("Successfully fetch data from excel.....");
            List<List<Object>> valuesrows1 = response.getValues();
            row = valuesrows1.stream().flatMap(Collection::stream).collect(Collectors.toList());
            System.out.println("Value of the list: " + row);
        } catch (GoogleJsonResponseException e) {
            System.err.println(e.getDetails());
        }
        return row;
    }

    public static String getExcelValue(String value, List<Object> rowHeader, List<Object> rowValues) {
        String result = "";
        try {
            if (rowValues == null || rowValues.isEmpty() || rowHeader == null || rowHeader.isEmpty()) {
                System.out.println("No data found excel for: " + value);
            } else {
                result = rowValues.get(rowHeader.indexOf(value)).toString();
            }
        } catch (IndexOutOfBoundsException e) {
            System.out.println("Exception : " + e.getMessage());
            Assert.fail("Value not found in excel for " + value + " -> Exception: " + e.getMessage());
        }
        return result;
    }



    public static List<List<Object>> NewCreateSheet(String spreadsheetId, String range)
            throws IOException, GeneralSecurityException {

        System.out.println("Fetching data from range: " + range);
        final NetHttpTransport HTTP_TRANSPORT = GoogleNetHttpTransport.newTrustedTransport();
        Sheets service;

        try {
            if (Objects.equals(System.getenv("Config"), "Local") && credentials == null) {
                GoogleCredentials LocalCredentials = getCredentialsLocal();
                service = new Sheets.Builder(HTTP_TRANSPORT, JSON_FACTORY, new HttpCredentialsAdapter(LocalCredentials))
                        .setApplicationName(APPLICATION_NAME)
                        .build();
            } else if (Objects.equals(System.getenv("Config"), "Local")) {
                GoogleCredentials LocalCredentials = getCredentialsLocal();
                service = new Sheets.Builder(HTTP_TRANSPORT, JSON_FACTORY, new HttpCredentialsAdapter(LocalCredentials))
                        .setApplicationName(APPLICATION_NAME)
                        .build();
            } else {
                ComputeCredential credential = getCredentials();
                service = new Sheets.Builder(HTTP_TRANSPORT, JSON_FACTORY, credential)
                        .setApplicationName(APPLICATION_NAME)
                        .build();
            }

            // Fetch the sheet data
            ValueRange response = service.spreadsheets().values()
                    .get(spreadsheetId, range)
                    .execute();


            List<List<Object>> values = response.getValues();
            if (values == null || values.isEmpty()) {
                System.out.println("No data found.");
                return new ArrayList<>();
            }

            System.out.println(" #####New Sheet Successfully fetched " + values.size() + " rows from Google Sheets.");
            return values;

        } catch (GoogleJsonResponseException e) {
            System.err.println("Google Sheets API Error: " + e.getDetails());
            throw e;
        }
    }

    private static Sheets getSheetsService() throws Exception {
        InputStream credentialsStream = SheetApi.class
                .getClassLoader()
                .getResourceAsStream(
                        ConfigLoader.getInstance().getString("google.sheet.credentials.path")
                );

        if (credentialsStream == null) {
            throw new RuntimeException("Service account JSON not found in resources");
        }

        GoogleCredentials credentials = GoogleCredentials
                .fromStream(credentialsStream)
                .createScoped(Collections.singleton(SheetsScopes.SPREADSHEETS_READONLY));

        return new Sheets.Builder(
                new NetHttpTransport(),
                JacksonFactory.getDefaultInstance(),
                new HttpCredentialsAdapter(credentials)
        )
                .setApplicationName(
                        ConfigLoader.getInstance().getString("google.sheet.application.name")

                )
                .build();
    }

}
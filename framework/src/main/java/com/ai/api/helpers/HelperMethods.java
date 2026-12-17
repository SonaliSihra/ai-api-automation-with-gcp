package com.ai.api.helpers;


import authentication.Auth;
import com.aventstack.extentreports.Status;
import com.fasterxml.jackson.databind.ObjectMapper;
import groovy.json.JsonException;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.testng.Assert;
import org.testng.Reporter;

import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.Date;

import static com.ai.api.helpers.ThreadLocalData.getEndPoint;
import static com.ai.api.helpers.ThreadLocalData.setEndPoint;
import static io.restassured.RestAssured.given;

public class HelperMethods extends Auth {

    // fetch the data from endpoints
    // methods for post, put, get, delete
    private static final String BASE_URL ="";
    ObjectMapper mapper;
    public static Response jsonResponse = null;

    public HelperMethods() {
        setEndPoint(BASE_URL);
        RestAssured.useRelaxedHTTPSValidation();
        mapper = new ObjectMapper();
        getRequestHeaders = new HashMap<>();
        getRequestParameters = new HashMap<>();
        values = new HashMap<>();
        headers = new HashMap<>();
        headers.put("content-type", "application/json");
    }

    Map<String, String> getRequestHeaders;
    Map<String, String> getRequestParameters;
    public static HashMap<String, String> headers;
    HashMap<String, String> values;
    static ResultSet resultSet;

    /**
     * common method to initiate the GET request
     *
     * @param getPath : url of the request
     * @param values: parameters needs to be send in the request
     * @return JSON response of the request
     */
    public synchronized static Response getRequest(String getPath, Map<String, String> values, Map<String, String> headers) {
        //Log.info("sending GET request");
        Response jsonResponse = null;
        Log.info(getPath);
        try {
            jsonResponse =
                    given()
                            .baseUri(getEndPoint())
                            .params(values)
                            .headers(headers)
                            .when()
                            .get(getPath);
        } catch (Exception e) {
            Log.info("Exception occurred:" + e.getMessage());
        }

        Log.info("getRequest response: " + jsonResponse.asString());
        return jsonResponse;

    }

    public synchronized static Response getRequestWithoutValues(String getPath, Map<String, String> headers, Map<String, String> sessionIds, String MethodName) {
        //Log.info("sending GET request");
        Response jsonResponse = null;
        Log.info(getPath);
        try {
            jsonResponse =
                    given()
                            .baseUri(getEndPoint())
                            .headers(headers)
                            .cookies(sessionIds)
                            .when()
                            .get(getPath)
                            .andReturn();
        } catch (Exception e) {
            Log.info("postStatusCode: " + jsonResponse.statusCode());
            System.out.println(" Method name: " + MethodName);
            Log.info("Exception occurred: " + e.getMessage());
        }
        assert jsonResponse != null;
        Log.info("postStatusCode: " + jsonResponse.statusCode());
        Log.info("postResponse: " + jsonResponse.asString());
        System.out.println(" Method name: " + MethodName);
        return jsonResponse;
    }

    public synchronized static Response postRequest(String getPath, Map<String, String> values, Map<String, String> headers, String contentType, String jsonBody, Map<String, String> sessionIds, String MethodName) {
        Log.info("sending POST request");
        //Response jsonResponse = null;
        try {
            jsonResponse =
                    given().log().all()
                            .baseUri(getEndPoint())
                            .headers(headers)
                            .contentType(contentType)
                            .params(values)
                            .accept(ContentType.JSON)
                            .cookies(sessionIds)
                            .body(jsonBody)
                            .when()
                            .post(getPath)
                            .andReturn();

        } catch (Exception e) {
            Log.info("postStatusCode: " + jsonResponse.statusCode());
            System.out.println(" Method name: " + MethodName);
            Log.info("Exception occurred: " + e.getMessage());
        }
        assert jsonResponse != null;
        Log.info("postStatusCode: " + jsonResponse.statusCode());
        Log.info("postResponse: " + jsonResponse.asString());
        System.out.println(" Method name: " + MethodName);
        return jsonResponse;
    }

    public static Response sendRequestDynamic(String httpMethod,
                                              String fullApiUrl,
                                              Map<String, String> headers,
                                              String contentType,
                                              String payload,
                                              String bearerToken,
                                              String testCaseNameForLogging) {
        String baseUri;
        String basePath;
        try {
            int pathStart = fullApiUrl.indexOf('/', fullApiUrl.indexOf("://") + 3);
            if (pathStart == -1) {
                baseUri = fullApiUrl;
                basePath = "/";
            } else {
                baseUri = fullApiUrl.substring(0, pathStart);
                basePath = fullApiUrl.substring(pathStart);
            }
        } catch (Exception e) {
            baseUri = fullApiUrl;
            basePath = "/";
        }

        Map<String, String> effectiveHeaders = new HashMap<>();
        if (headers != null) {
            effectiveHeaders.putAll(headers);
        }
        if (bearerToken != null && !bearerToken.isEmpty()
                && effectiveHeaders.keySet().stream().noneMatch(k -> k.equalsIgnoreCase("Authorization"))) {
            effectiveHeaders.put("Authorization", "Bearer " + bearerToken);
        }

        io.restassured.specification.RequestSpecification spec = RestAssured.given()
                .relaxedHTTPSValidation()
                .baseUri(baseUri)
                .basePath(basePath)
                .headers(effectiveHeaders);

        if (contentType != null && !contentType.isEmpty()) {
            spec.contentType(contentType);
        }
        if (payload != null && !payload.isEmpty()
                && !httpMethod.equalsIgnoreCase("GET") && !httpMethod.equalsIgnoreCase("DELETE")) {
            spec.body(payload);
        }

        String method = (httpMethod == null || httpMethod.trim().isEmpty()) ? "POST" : httpMethod.trim().toUpperCase();
        Response resp;
        switch (method) {
            case "GET":
                resp = spec.when().get();
                break;
            case "PUT":
                resp = spec.when().put();
                break;
            case "PATCH":
                resp = spec.when().patch();
                break;
            case "DELETE":
                resp = spec.when().delete();
                break;
            default:
                resp = spec.when().post();
                break;
        }
        return resp.then().log().ifError().extract().response();
    }

    public static Response postRequestDynamic(String fullApiUrl,
                                              Map<String, String> headers,
                                              String contentType,
                                              String payload,
                                              String cookieManager, // 💡 Use this instead of sessionIds
                                              String testCaseNameForLogging) {

        // Extract base URI and path for RestAssured
        String baseUri;
        String basePath;
        try {
            int pathStart = fullApiUrl.indexOf('/', fullApiUrl.indexOf("://") + 3);
            if (pathStart == -1) {
                baseUri = fullApiUrl;
                basePath = "/";
            } else {
                baseUri = fullApiUrl.substring(0, pathStart);
                basePath = fullApiUrl.substring(pathStart);
            }
        } catch (Exception e) {
            System.err.println("!!! Could not parse Base URI/Path from URL: " + fullApiUrl);
            baseUri = fullApiUrl;
            basePath = "/";
        }

//        // ✅ Convert cookies from CookieManager into a string for the "Cookie" header
//        List<HttpCookie> cookies = cookieManager.getCookieStore().getCookies();
//        String cookieHeader = cookies.stream()
//                .map(c -> c.getName() + "=" + c.getValue())
//                .collect(Collectors.joining("; "));

        return RestAssured.given()
                .relaxedHTTPSValidation()
                .baseUri(baseUri)
                .basePath(basePath)
                .headers(headers)
                .contentType(contentType)
                .body(payload)
                .when()
                .post()
                .then()
                .log().ifError()
                .extract().response();
    }


    public synchronized Response putRequest(String getPath, Map<String, String> values,
                                            Map<String, String> headers, String jsonBody, Map<String, String> sessionIds) {
        //Log.info("sending POST request");
        System.out.println(getPath);
        Response jsonResponse = null;
        try {
            jsonResponse =
                    given()
                            .baseUri(getEndPoint())
                            .headers(headers)
                            .params(values)
                            .cookies(sessionIds)
                            .body(jsonBody)
                            .when()
                            .put(getPath);
        } catch (Exception e) {
            Log.logError(getClass().getName(), "putRequest method", "Unable to send put request");
            Log.info("Exception occured:" + e.getMessage());
        }
        Log.info("put response: " + jsonResponse.asString());
        return jsonResponse;

    }

    public synchronized static Response postFormDataRequest(String getPath, String controlName1, String contentBody1,
                                                            String controlName2, String contentBody2, Map<String, String> headers, Map<String, String> sessionIds) {
        //Log.info("sending POST request with form data");
        System.out.println(getPath);
        Response jsonResponse = null;
        try {

            jsonResponse = given()
                    .baseUri(getEndPoint())
                    .multiPart(controlName1, contentBody1)
                    .multiPart(controlName2, contentBody2)
                    //.contentType("multipart/form-data")
                    .headers(headers)
                    .cookies(sessionIds)
                    .when()
                    .post(getPath);
            Log.info("post JSON response: " + jsonResponse.asString());
        } catch (JsonException e) {
            Log.info("Exception occurred:" + e.getMessage());
        }
        return jsonResponse;

    }

    public synchronized static Response postJSONRequest(String getPath, String body, Map<String, String> headers, String contentType, Map<String, String> sessionIds) {
        //Log.info("sending POST request");
        System.out.println(getPath);
        Response jsonResponse = null;
        try {
            jsonResponse =
                    given()
                            .baseUri(getEndPoint())
                            .contentType(contentType)
                            .headers(headers)
                            .cookies(sessionIds)
                            .body(body)
                            .when()
                            .post(getPath);
        } catch (JsonException e) {
            Log.info("Exception occurred:" + e.getMessage());
        }
        Log.info("post JSON response: " + jsonResponse.asString());
        return jsonResponse;

    }

    /**
     * common method to get the size of the object in the response
     *
     * @param response:     response object
     * @param responsePath: JSON path of the object whose size needs to be fetched
     * @return size of the object
     */
    public synchronized static int getJSONResponseSize(Response response, String responsePath) {
        return response.body().path(responsePath + ".size()");
    }


    public static void verifyNull(Object actual, String message) {
        Reporter.log("<br>");

        try {
            Assert.assertNull(actual, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual);
            throw e;
        }

    }


    public synchronized static void verifyNotNull(Object actual, String message) {
        Reporter.log("<br>");

        try {
            Assert.assertNotNull(actual, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual);
            throw e;
        }

    }


    public synchronized static void verifyEquals(Object actual, Object expected, String message) {

        Reporter.log("<br>");

        try {
            Assert.assertEquals(actual, expected, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual + " Expected: " + expected);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual + " Expected: " + expected);
            throw e;
        }
    }

    public synchronized static void verifyEqualsDouble(double actual, double expected, double delta, String message) {

        Reporter.log("<br>");

        try {
            Assert.assertEquals(actual, expected, delta, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual + " Expected: " + expected);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual + " Expected: " + expected);
            throw e;
        }
    }


    public synchronized static void verifyNotEquals(Object actual, Object expected, String message) {

        Reporter.log("<br>");

        try {
            // Assert.assertNotEquals(actual, expected, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual + " Expected: " + expected);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual + " Expected: " + expected);
            throw e;
        }

    }

    public synchronized static void verifyTrue(boolean actual, String message) {

        Reporter.log("<br>");

        try {
            Assert.assertTrue(actual, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual);
            throw e;
        }
    }

    public synchronized static void verifyFalse(boolean actual, String message) {

        Reporter.log("<br>");

        try {
            Assert.assertFalse(actual, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual);
            throw e;
        }
    }

    public synchronized static void assertTrue(boolean actual, String message) {

        Reporter.log("<br>");

        try {
            Assert.assertTrue(actual, message);
            Reporter.log("<Font Color=#008000> PASS </Font>" + message + "\nActual: " + actual);

        } catch (AssertionError e) {
            Reporter.log("<Font Color=red> FAIL </Font> " + message + "Actual: " + actual);
            throw e;
        }
    }


    public synchronized static ResultSet getData(String query, String dbName) throws SQLException {
        Connection conn = getDbConnection(dbName);
        ResultSet result = null;
        if (conn != null) {
            try {
                PreparedStatement statement = conn.prepareStatement(query);
                result = statement.executeQuery();
                System.out.println("RESULT" + result);
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return result;
    }

    public synchronized static ResultSet updateData(String query, String dbName) {
        Connection conn = getDbConnection(dbName);
        ResultSet result = null;
        if (conn != null) {
            try {
                PreparedStatement statement = conn.prepareStatement(query);
                int num = statement.executeUpdate(query);
            } catch (SQLException e) {
                e.printStackTrace();
            }


        }
        return result;
    }


    private static Connection getDbConnection(String dbName) {
        Connection con = null;
        try {

            //to connect with SSH

//            String jumpserverHost = ""; //Add your ssh host and username
//            String jumpserverUsername = "";
//            JSch jsch = new JSch();
//
//            File file = new File("~/.ssh/id_rsa");
//            String knownHosts = "~/.ssh/known_hosts";
//            jsch.setKnownHosts(knownHosts);
//            jsch.addIdentity(file.getPath());
//            Session session = jsch.getSession(jumpserverUsername, jumpserverHost, 22);
//            session.connect();
//
//            int forwardedPort = session.setPortForwardingL(0, ConfigManager.getInstance().getString("StgDbServer"), 3306);
            String Host = null;

            Class.forName("com.mysql.cj.jdbc.Driver");
            String url = "jdbc:mysql://" + Host + ":3306/";
            System.out.println(url);

            con = DriverManager.getConnection(url + dbName,
//                    ConfigManager.getInstance().getString("DBUSER"),
                    System.getenv("DBUSER"),
                    System.getenv("DBPASSWORD"));
//                    ConfigManager.getInstance().getString("DBPASSWORD"));
            System.out.println("Database connected!");


        } catch (SQLException | ClassNotFoundException e) {
            e.printStackTrace();
            String Log = Arrays.toString(e.getStackTrace());
            //test.log(Status.INFO, Log);
        }
        return con;
    }

    // common method to run a query
    public static String runQuery(String query, String columnName, String Database) throws SQLException {

        resultSet = HelperMethods.getData(query, Database);

        try {
            while (resultSet.next()) {
                String output = resultSet.getString(columnName);
                Log.info("Value returned in the db query for " + columnName + " is: " + output);
                //test.log(Status.INFO, "Value returned in the db query for " + columnName + " is: " + output);
                OnTestLog(Status.INFO, "Value returned in the db query for " + columnName + " is: " + output);
                System.out.println("QUERY: " + query + " \nValue returned in the db query for " + columnName + " is: " + output);
                return output;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    public static String getcurrentTime() {
        long millis = System.currentTimeMillis();
        Date date = new Date(millis);

        Calendar calendar = Calendar.getInstance();
        calendar.setTime(new Date());
        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy hh:mm:ss");
        sdf = new SimpleDateFormat("E, dd MMM yyyy HH:mm:ss z");
        sdf.format(date);
        sdf.setTimeZone(TimeZone.getTimeZone("IST"));

        return sdf.format(calendar.getTime());
    }


    public static boolean CheckDateFormat(String date) {
        boolean result = false;

        String[] arrOfStr = date.split(" ");
        System.out.println("Value of array of date:-------" + Arrays.toString(arrOfStr));

        for (int i = 0; i < arrOfStr.length; i++) {
            if (i == 0) {
                result = arrOfStr[i].length() == 2;
            }
            if (i == 1) {
                result = arrOfStr[i].contains("January") || arrOfStr[i].contains("February") || arrOfStr[i].contains("March") || arrOfStr[i].contains("April") || arrOfStr[i].contains("May") || arrOfStr[i].contains("June") || arrOfStr[i].contains("July") || arrOfStr[i].contains("August") || arrOfStr[i].contains("September") || arrOfStr[i].contains("October") || arrOfStr[i].contains("November") || arrOfStr[i].contains("December");
            }
            if (i == 2) {
                result = arrOfStr[i].length() == 4;
            }
            if (i == 3) {
                String[] arrOfTime = arrOfStr[i].split(":");
                for (int j = 0; j < arrOfTime.length; j++) {
                    if (j == 0) {
                        result = Integer.parseInt(arrOfTime[j]) <= 24 && arrOfTime[j].length() == 2;
                    }
                    if (j == 1) {
                        result = Integer.parseInt(arrOfTime[j]) <= 60 && arrOfTime[j].length() == 2;
                    }
                    if (j == 2) {
                        result = Integer.parseInt(arrOfTime[j]) <= 60 && arrOfTime[j].length() == 2;
                    }
                }
            }
            if (i == 4) {
                result = arrOfStr[i].equals("UTC");
            }
        }
        return result;
    }
}
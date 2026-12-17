package authentication;

import com.ai.api.helpers.ExtentReport.BaseTest;
import com.ai.api.utils.ConfigLoader;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.util.HashMap;
import java.util.Map;

public class Auth extends BaseTest {

    public static String session;

    public static synchronized String getAccessToken() {
        if (session == null) {
            session = generateNewToken();
        }
        return session;
    }

    private static String generateNewToken() {
        ConfigLoader cfg = ConfigLoader.getInstance();
        String authUrl = cfg.getString("AuthUrl");
        if (authUrl == null || authUrl.isEmpty()) {
            throw new IllegalStateException("auth.enabled=true but 'AuthUrl' is not set in config.properties.");
        }

        Map<String, String> credentials = new HashMap<>();
        credentials.put("username", cfg.getString("auth.username", ""));
        credentials.put("password", cfg.getString("auth.password", ""));

        Response response = RestAssured.given()
                .relaxedHTTPSValidation()
                .contentType(ContentType.JSON)
                .body(credentials)
                .when()
                .post(authUrl);

        if (response.getStatusCode() == 200) {
            return response.jsonPath().getString("access_token");
        } else {
            throw new RuntimeException("Authentication failed! Status Code: " + response.getStatusCode());
        }
    }

    public static synchronized void invalidateToken() {
        session = null;
    }
}

# AI API Automation

REST API automation framework built with Rest-Assured, TestNG, Google Sheets, and Google Cloud's Agent Platform (Gemini). Test cases live in a Google Sheet, and Gemini handles dynamic request payload generation, response value extraction, and response validation.

## Prerequisites

- Java 11+ with `JAVA_HOME` pointing to the JDK root folder (not `\bin`)
- Apache Maven 3.9+ (`mvn -version` should work in your terminal)
- A Google Cloud project linked to an active paid billing account (Google Cloud Free Trial credits started on or after Nov 16, 2026 do not cover Gemini / Agent Platform calls)

## Setup

1. In Google Cloud Console, select your project and enable:
   - **Agent Platform API** (`aiplatform.googleapis.com`)
   - **Google Sheets API** (`sheets.googleapis.com`)
2. Under **IAM & Admin → Service Accounts**, create a service account and download its JSON key.
3. Under **IAM & Admin → IAM**, grant that service account the **Agent Platform User** role (`roles/aiplatform.user`).
4. Save the downloaded key as:
   ```text
   framework/src/main/resources/service-account.json
   ```
   (Or set `GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json`.)
5. Share your Google Sheet with the service account's `client_email` (found inside the JSON key) with **Editor** access.
6. Update `framework/src/main/resources/config.properties`:
   ```properties
   excelSheet=your_spreadsheet_id_here
   googleCloudRegion=asia-south1
   geminiModel=gemini-3.5-flash-lite
   ```
   `googleCloudProjectId` is picked up automatically from `service-account.json`, or you can set it explicitly in `config.properties`.

## Running tests

From inside `framework/`:

```bash
mvn test
```

To filter by group or change thread count:

```bash
mvn test -Dgroups=smoke -DthreadCount=2
```

On macOS/Linux, you can also run `./run_test_suite.sh` from the root directory. Extent HTML and PDF reports are generated under `framework/Reports/Extent-Reports/`.

## Google Sheet structure

- **SheetsToRun**: Lists which test tabs to run, starting in `A2` (e.g. `WeatherTests`).
- **Test tab (e.g. `WeatherTests`)**: Columns are `Test_Case_Name`, `testCaseDescription`, `Description`, `baseurl`, `url`, `httpMethod`, `test group name`, `Validations`, `Validation_Name`, `headers`, `toPrint`, `nameToPrint`, `whichKeys`.
  - `httpMethod` defaults to `POST` if left blank.
  - Put multiple validations on separate lines in the same cell (or on subsequent rows with `Test_Case_Name` blank). If `Validations` is empty, the test checks for a 2xx status code without calling Gemini.
  - Set `toPrint` to `true` and list comma-separated keys in `whichKeys` to save response values into `TestData` for later tests (`nameToPrint` is the target test case name).
- **TestData**: Columns `TestCaseName`, `KeyName`, `Value` for passing extracted values between tests.
- **CostEstimate** (optional): Columns `TimeStamp`, `totalGeminiCallCount`, `totalEstimateCost`, `totalInputTokenCount`, `totalOutputTokenCount`. Updated automatically at the end of a run.
- **SheetLink**: Input and output price per 1k tokens in `B2` and `C2` if you want to override the defaults in `config.properties`. Sample sheet link -> https://docs.google.com/spreadsheets/d/11YN4u_slowAaTdLVAtBTlA2vrFjXWO0PK5zm_2U39WQ/edit?usp=sharing

## Keeping costs low

- Default model is `gemini-3.5-flash-lite` in `asia-south1` with `maxOutputTokens=1024`.
- Set a small monthly budget alert in Google Cloud **Billing → Budgets & alerts** before running larger suites.
- When `Description` is already a valid JSON object and `ai.skipPayloadGenerationIfValidJson=true`, that JSON is sent directly without calling Gemini.
- Large API responses are trimmed at `ai.maxResponseChars` (default `8000`) before being sent for validation.

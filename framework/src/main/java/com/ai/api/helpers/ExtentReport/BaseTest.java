package com.ai.api.helpers.ExtentReport;

import com.aventstack.extentreports.ExtentReports;
import com.aventstack.extentreports.ExtentTest;
import com.aventstack.extentreports.Status;
import com.aventstack.extentreports.markuputils.ExtentColor;
import com.aventstack.extentreports.markuputils.MarkupHelper;
import com.aventstack.extentreports.reporter.ExtentSparkReporter;
import com.aventstack.extentreports.reporter.configuration.Protocol;
import com.ai.api.helpers.Log;
import com.ai.api.utils.ConfigLoader;
import org.json.simple.parser.ParseException;
import org.testng.ITestContext;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeSuite;
import tech.grasshopper.reporter.ExtentPDFReporter;

import java.io.File;
import java.io.IOException;
import java.util.Map;

import static com.ai.api.helpers.HelperMethods.getcurrentTime;
import static com.ai.api.helpers.SendEmail.SendEmailPdf;
import static com.ai.api.helpers.ThreadLocalData.printValues;

public class BaseTest {
    public static ExtentSparkReporter spark;
    public static ExtentReports extent;
    public static ExtentPDFReporter pdfReporter;
    public static String ReportName;
    public static String TestXMLFileName;
    String currentTime = getcurrentTime().replaceAll("[: ,]", "_");
    private static ThreadLocal<ExtentTest> extent_test = new ThreadLocal<>();

    @BeforeSuite(alwaysRun = true)
    public void setup(ITestContext context) throws IOException {
        String htmlPath = "Reports/Extent-Reports/html_" + currentTime;

        spark = new ExtentSparkReporter(htmlPath);
        spark.config().setReportName("Automation Test Report");
        spark.config().setDocumentTitle("Automation report");
        spark.config().setEncoding("utf-8");
        spark.config().setProtocol(Protocol.HTTPS);
        spark.config().setTimeStampFormat("EEEE, MMMM dd, yyyy, hh:mm a '('zzz')'");
        extent = new ExtentReports();

        String pdfDir = "Reports/Extent-Reports/pdf-report_" + currentTime;
        pdfReporter = new ExtentPDFReporter(pdfDir);
        File pdfConfig = new File("src/test/resources/pdf-config.json");
        if (pdfConfig.exists()) {
            pdfReporter.loadJSONConfig(pdfConfig);
        }

        ReportName = pdfDir + "/report.pdf";

        extent.setSystemInfo("Environment", ConfigLoader.getInstance().getString("env", "Staging"));
        extent.setSystemInfo("TestType", "AI API Automation");

        extent.attachReporter(spark);
        extent.attachReporter(pdfReporter);
        System.out.println("TestXMLFileName---->" + getSuiteName(context));
    }

    private String getTestCaseName(ITestResult result) {
        String testCaseName = result.getMethod().getMethodName();
        Object[] params = result.getParameters();
        if (params != null && params.length > 0) {
            Object firstParam = params[0];
            if (firstParam instanceof String) {
                testCaseName = (String) firstParam;
            } else if (firstParam instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, String> dataMap = (Map<String, String>) firstParam;
                if (dataMap.containsKey("Test_Case_Name")) {
                    testCaseName = dataMap.get("Test_Case_Name");
                }
            }
        }
        return testCaseName;
    }

    public synchronized static ExtentTest getTest() {
        return extent_test.get();
    }

    public synchronized ExtentTest onTestCreate(String testName, String description, String[] category) {
        ExtentTest test = extent.createTest(testName, description);
        if (category != null && category.length > 0 && category[0] != null && !category[0].isEmpty()) {
            test.assignCategory(category);
        }
        extent_test.set(test);
        return getTest();
    }

    public static String getSuiteName(ITestContext context) {
        TestXMLFileName = context.getCurrentXmlTest().getSuite().getName();
        return TestXMLFileName;
    }

    private synchronized void onTestSkipped(ITestResult result) {
        if (getTest() == null) return;
        String testCaseName = getTestCaseName(result);
        getTest().skip(MarkupHelper.createLabel(testCaseName + " Test case is skipped", ExtentColor.YELLOW));
        if (result.getThrowable() != null) {
            getTest().skip(result.getThrowable());
        }
        Log.info((long) result.getStatus());
    }

    private synchronized void onTestSuccess(ITestResult result) {
        if (getTest() == null) return;
        String testCaseName = getTestCaseName(result);
        getTest().pass(MarkupHelper.createLabel(testCaseName + " Test case is passed", ExtentColor.GREEN));
    }

    private synchronized void onTestFailure(ITestResult result) {
        if (getTest() == null) return;
        String testCaseName = getTestCaseName(result);
        getTest().fail(MarkupHelper.createLabel(testCaseName + " Test case is failed", ExtentColor.RED));
        if (result.getThrowable() != null) {
            getTest().fail(result.getThrowable());
        }
    }

    public synchronized static void OnTestLog(Status status, String message) {
        if (getTest() != null) {
            getTest().log(status, message);
        }
    }

    @AfterMethod(alwaysRun = true)
    public void getResult(ITestResult result) {
        String testCaseName = getTestCaseName(result);
        if (result.getStatus() == ITestResult.FAILURE) {
            onTestFailure(result);
            System.out.println("\u001B[31mTest case is FAIL  Test Case Name:  " + testCaseName + "\u001B[0m");
        } else if (result.getStatus() == ITestResult.SUCCESS) {
            onTestSuccess(result);
            System.out.println("\u001B[32mTest case is PASS  Test Case Name:  " + testCaseName + "\u001B[0m");
        } else {
            onTestSkipped(result);
            System.out.println("\u001B[33mTest case is SKIP  Test Case Name:  " + testCaseName + "\u001B[0m");
        }
    }

    @AfterSuite(alwaysRun = true)
    public void tearDown(ITestContext context) throws IOException, ParseException {
        if (extent != null) {
            extent.flush();
        }

        boolean sendGridEnabled = ConfigLoader.getInstance().getBoolean("sendgrid.enabled", false);
        String apiKey = System.getenv("SENDGRID_API_KEY");
        if (sendGridEnabled && apiKey != null && !apiKey.isEmpty() && new File(ReportName).exists()) {
            String groups = System.getenv("Dgroups");
            String subject = context.getCurrentXmlTest().getSuite().getName()
                    + (groups != null ? " " + groups : "")
                    + " Automation Report " + currentTime;
            SendEmailPdf(subject, "Please find the test report attached with this email.", ReportName);
        } else {
            System.out.println("SendGrid email skipped (set sendgrid.enabled=true and SENDGRID_API_KEY to enable).");
        }
        printValues();
    }
}

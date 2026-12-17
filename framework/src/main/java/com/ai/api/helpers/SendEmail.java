package com.ai.api.helpers;

import com.ai.api.utils.ConfigLoader;
import com.sendgrid.*;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Attachments;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import org.json.simple.parser.ParseException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;

public class SendEmail {

    public static void SendEmailPdf(String subject, String msg, String ReportNamePDF) throws IOException, ParseException {

        Path file = Paths.get(ReportNamePDF);
        Attachments attachments = new Attachments();
        attachments.setFilename(file.getFileName().toString());
        attachments.setType("application/pdf");
        attachments.setDisposition("attachment");

        byte[] attachmentContentBytes = Files.readAllBytes(file);
        String attachmentContent = Base64.getEncoder().encodeToString(attachmentContentBytes);
        attachments.setContent(attachmentContent);

        Email from = new Email(ConfigLoader.getInstance().getString("SendGridFrom"));
        Email to = new Email(ConfigLoader.getInstance().getString("SendGridTo"));
        Content content = new Content("text/plain", msg);
        Mail mail = new Mail(from, subject, to, content);

        //Second method for fetching multiple recipients value from email.json file.
//        final Mail mail = new Mail();
//
//        mail.setFrom(new Email(ConfigManager.getInstance().getString("SendGridFrom")));
//        mail.setSubject(subject);
//
//        List<String> ToEmails = new ArrayList<>();
//        JSONParser jsonParser = new JSONParser();
//        String Path = System.getProperty("user.dir") + "/src/main/resources/email.json";
//        Log.info("Path of the email.json file" + Path);
//        JSONObject jsonObject = (JSONObject) jsonParser.parse(new FileReader(Path));
//        JSONArray jsonArray = (JSONArray) jsonObject.get("email");
//        //Iterating the contents of the email array
//        for (Object o : jsonArray) {
//            ToEmails.add((String) o);
//        }
//        Log.info("List of emails found: " + ToEmails);
//
//        final Personalization personalization = new Personalization();
//        for (String toEmail : ToEmails) {
//            personalization.addTo(new Email(toEmail));
//        }
//        mail.addPersonalization(personalization);

        mail.addAttachments(attachments);

        //SendGrid sg = new SendGrid(ConfigManager.getInstance().getString("SENDGRID_API_KEY"));
        SendGrid sg = new SendGrid(System.getenv("SENDGRID_API_KEY"));
        Request request = new Request();
        try {
            request.setMethod(Method.POST);
            request.setEndpoint("mail/send");
            request.setBody(mail.build());
            Response response = sg.api(request);
            Log.info("SendGrid api status code: " + response.getStatusCode());
            Log.info("SendGrid api body: " + response.getBody());
            Log.info("SendGrid api headers: " + response.getHeaders());
        } catch (IOException ex) {
            throw ex;
        }
    }
}
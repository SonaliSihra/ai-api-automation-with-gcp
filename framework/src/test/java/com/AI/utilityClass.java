package com.AI;


import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.stream.Collectors;

public class utilityClass {
    /**
     * Formats the actual API response and the specific validation criteria from the sheet
     * into a structured JSON prompt for Gemini's validation step.
     * It asks Gemini to return results in a format expected by the isAllTrue method.
     *
     * @param response The raw API response string.
     * @param testData A Map containing lists of validation descriptions ("Validations")
     *                 and their corresponding names ("Validation_Name"), parsed from the sheet row.
     * @return A JSON string prompt for Gemini.
     */
    public static String formatTestDataDynamic(String response, String statusCode, Map<String, List<String>> testData) {
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode rootNode = mapper.createObjectNode(); // Create the main JSON object for the prompt

        try {
            // Parse the response JSON and attach it under "actualResponse"
            JsonNode actualResponseNode = mapper.readTree(response);
            rootNode.set("actualResponse", actualResponseNode);
        } catch (JsonProcessingException e) {
            // Fallback: if the response is not valid JSON, store it as plain text
            rootNode.put("actualResponse", response);
        }

// Add status code to the prompt JSON
        rootNode.put("statusCode", statusCode);


        // 2. Add the specific validation criteria for this test case.
        Map<String, String> validationCriteriaMap = new LinkedHashMap<>(); // Use LinkedHashMap to keep order as read from sheet
        List<String> validations = new ArrayList<>();
        List<String> validationNames = new ArrayList<>();

// Split multi-line strings from sheet into individual lines
        for (String val : testData.getOrDefault("Validations", Collections.emptyList())) {
            if (val != null) validations.addAll(Arrays.asList(val.split("\\r?\\n")));
        }
        for (String name : testData.getOrDefault("Validation_Name", Collections.emptyList())) {
            if (name != null) validationNames.addAll(Arrays.asList(name.split("\\r?\\n")));
        }

        int maxSize = Math.max(validations.size(), validationNames.size());

//        System.out.println("Validations List: " + validations);
//        System.out.println("Validation Names List: " + validationNames);

        for (int i = 0; i < maxSize; i++) {
            String validationText = (i < validations.size() && validations.get(i) != null) ? validations.get(i).trim() : "";
            // Use a default name if the validation name is missing but the text exists
            String validationName = (i < validationNames.size() && validationNames.get(i) != null) ? validationNames.get(i).trim() : "rule_" + (i + 1);

            // Ensure we have a valid name and potentially some text
            if (validationName.isEmpty() && !validationText.isEmpty()) {
                validationName = "rule_" + (i + 1); // Assign default name if empty
            }

            // Add to map if we have a name
            if (!validationText.isEmpty()) {
                if (validationName.isEmpty()) {
                    validationName = "rule_" + (i + 1);
                }
                validationCriteriaMap.put(validationName, validationText);
            }
        }
        // Add the structured criteria map to the main prompt JSON object
        if (!validationCriteriaMap.isEmpty()) {
            rootNode.set("validationCriteria", mapper.valueToTree(validationCriteriaMap));
        } else {
            System.out.println("Warning: No validation criteria found for this test case.");
            // Optionally add a default criteria node or leave it out
            rootNode.putObject("validationCriteria"); // Add empty object
        }
        // 3. Add clear instructions for Gemini.
        String instruction = "Analyze the 'actualResponse' based on the rules defined in 'validationCriteria'. " +
                "If available, use additional context from 'spannerResult' to aid in validation decisions. " +
                "The keys in 'validationCriteria' are the names of the validation rules, and the values contain the rule descriptions. " +
                "Respond ONLY with a single, valid JSON object containing exactly one key: 'validation_results'. " +
                "The value associated with 'validation_results' must be another JSON object. " +
                "In this inner object, each key should be one of the original validation names from 'validationCriteria', " +
                "and its corresponding value must be a boolean: 'true' if the rule is satisfied by the 'actualResponse', and 'false' otherwise.";
        rootNode.put("instruction", instruction);

        // 4. Convert the complete prompt structure (rootNode) into a pretty-printed JSON string.
        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(rootNode);
        } catch (JsonProcessingException e) {
            System.err.println("!!! ERROR: Failed to serialize the prompt to JSON: " + e.getMessage());
            // Provide a minimal fallback error JSON string
            return "{\"error\":\"Failed to create JSON prompt for Gemini\", \"response_snippet\":\"" + response.substring(0, Math.min(100, response.length())) + "...\"}";
        }
    }

    /**
     * Parses the Gemini validation response (expected JSON format) and returns true
     * if and only if all boolean values under the "validation_results" object are true.
     *
     * @param geminiAnswer The JSON string response from Gemini.
     * @return True if all validations passed, false otherwise.
     */
    public static boolean isAllTrueDynamic(String geminiAnswer) {
        //System.out.println("Parsing Gemini Answer for validation: " + geminiAnswer);

        if (geminiAnswer == null || geminiAnswer.isEmpty() || geminiAnswer.contains("BLOCKED")) {
            System.out.println("Validation failed: Gemini answer is null, empty, or potentially blocked.");
            return false;
        }

        boolean allValid = true;  // Track final result

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode rootNode = mapper.readTree(geminiAnswer);

            if (rootNode.hasNonNull("validation_results") && rootNode.get("validation_results").isObject()) {
                JsonNode validationResultsNode = rootNode.get("validation_results");

                // System.out.println("-----validationResultsNode-----" + validationResultsNode.toString());
                if (validationResultsNode.isEmpty()) {
                    System.out.println("Validation note: 'validation_results' is empty. Assuming all false.");
                    return false;
                }

                Iterator<Map.Entry<String, JsonNode>> fields = validationResultsNode.fields();
                while (fields.hasNext()) {
                    Map.Entry<String, JsonNode> field = fields.next();
                    String key = field.getKey();
                    JsonNode valueNode = field.getValue();

                    if (valueNode.isBoolean()) {
                        if (valueNode.asBoolean()) {
                            System.out.println("✅ " + key + " = true");
                        } else {
                            System.out.println("❌ " + key + " = false");
                            allValid = false;
                        }
                    } else {
                        System.out.println("❌ " + key + " is not a boolean. Value: " + valueNode);
                        allValid = false;
                    }
                }

                System.out.println("Final validation result: " + allValid);
                return allValid;

            } else {
                System.out.println("Validation failed: Missing or invalid 'validation_results' object.");
                return false;
            }

        } catch (JsonProcessingException e) {
            System.out.println("Validation failed: Error parsing JSON. " + e.getMessage());
            return false;
        }
    }

    public static String extractJsonFromString(String text) {
        if (text == null) return null;
        // Look for JSON within triple backticks (markdown code block)
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("```json\\s*([\\s\\S]*?)\\s*```", java.util.regex.Pattern.DOTALL).matcher(text);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        // Look for JSON starting with { and ending with }
        matcher = java.util.regex.Pattern.compile("\\{.*\\}", java.util.regex.Pattern.DOTALL).matcher(text);
        if (matcher.find()) {
            // This is a bit simplistic; it will find the first '{' and last '}'
            int firstBrace = text.indexOf('{');
            int lastBrace = text.lastIndexOf('}');
            if (firstBrace != -1 && lastBrace != -1 && lastBrace > firstBrace) {
                return text.substring(firstBrace, lastBrace + 1).trim();
            }
        }
        // If no explicit markers, assume the whole string might be JSON (or a fragment)
        // This is risky if Gemini adds conversational text without markers.
        String trimmedText = text.trim();
        if (trimmedText.startsWith("{") && trimmedText.endsWith("}")) {
            return trimmedText;
        }
        return null; // Or return text if you want to try parsing it directly, but it might fail
    }

    public static Map<String, String> parseHeaders(String headerString) {
        return headerString == null ? new HashMap<>() :
                Arrays.stream(headerString.split("\\s*,\\s*"))
                        .map(s -> s.split("=", 2))
                        .filter(arr -> arr.length == 2)
                        .collect(Collectors.toMap(a -> a[0].trim(), a -> a[1].trim()));
    }

}

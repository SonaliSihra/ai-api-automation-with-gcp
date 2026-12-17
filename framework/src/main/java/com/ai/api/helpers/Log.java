package com.ai.api.helpers;

import org.apache.log4j.*;

/**
 * contains all the methods to show the logs on console
 */
public class Log {

    private static final Logger LOGGER = Logger.getLogger("logger");
    private static PatternLayout layout = new PatternLayout(
            "%d{dd MMM yyyy HH:mm:ss} %5p %c{1} - %m%n");
    private static FileAppender appender;
    private static ConsoleAppender consoleAppender;

    static {
        consoleAppender = new ConsoleAppender();
    }


    /**
     * method to display errors in log.
     *
     * @param className  name of class in which error occurred.
     * @param methodName name of method in which error occurred.
     * @param exception  stack trace of exception
     */
    public static void logError(String className, String methodName,
                                String exception) {
        LOGGER.addAppender(appender);
        LOGGER.setLevel(Level.INFO);
        LOGGER.info("ClassName :" + className);
        LOGGER.info("MethodName :" + methodName);
        LOGGER.info("Exception :" + "\u001B[31m" + exception + "\u001B[0m");
        LOGGER.info("-----------------------------------------------------------------------------------");
    }

    /**
     * method to display information in logs
     *
     * @param message message to be displayed
     */
    public static void info(String message) {
        consoleAppender.setName("Console");
        LOGGER.addAppender(consoleAppender);
        LOGGER.addAppender(appender);
        LOGGER.setLevel(Level.INFO);
        LOGGER.info(message);
    }


    public static void info(Long message) {
        consoleAppender.setName("Console");
        LOGGER.addAppender(consoleAppender);
        LOGGER.addAppender(appender);
        LOGGER.setLevel(Level.INFO);
        LOGGER.info(message);
    }
}
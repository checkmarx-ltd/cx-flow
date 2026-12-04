package com.checkmarx.flow.utils;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.Test;
import org.springframework.boot.logging.logback.ExtendedWhitespaceThrowableProxyConverter;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the text log patterns configured in application.yml and application-iast.yml
 * neutralize CR/LF (each CR or LF in the message is replaced by one space) in the message and in the
 * exception message, so user supplied values cannot forge additional log lines, while a normal
 * stack trace keeps its line structure.
 */
class LogPatternSanitizationTest {

    private static final String FORGED = "2024-01-01 INFO forged line";

    private String render(String file, String key, String message, Throwable t) throws Exception {
        Map<String, Object> yaml;
        try (InputStream in = Files.newInputStream(Paths.get("src/main/resources/" + file))) {
            yaml = new Yaml().load(in);
        }
        Map<?, ?> pattern = (Map<?, ?>) ((Map<?, ?>) yaml.get("logging")).get("pattern");
        String full = (String) pattern.get(key);
        // the part of the pattern that renders the message and the exception
        String part = full.substring(full.indexOf("%replace(%replace("));

        LoggerContext ctx = new LoggerContext();
        PatternLayout layout = new PatternLayout();
        layout.setContext(ctx);
        layout.getInstanceConverterMap().put("wEx", ExtendedWhitespaceThrowableProxyConverter::new);
        layout.setPattern(part);
        layout.start();

        Logger logger = ctx.getLogger("test");
        LoggingEvent event = new LoggingEvent("x", logger, Level.INFO, message, t, null);
        return layout.doLayout(event);
    }

    @Test
    void messageIsSanitizedInAllTextPatterns() throws Exception {
        for (String file : new String[]{"application.yml", "application-iast.yml"}) {
            for (String key : new String[]{"console", "file"}) {
                String out = render(file, key, "user input\r\n" + FORGED, null);
                String body = out.substring(0, out.length() - System.lineSeparator().length());
                String id = file + " " + key;
                assertFalse(body.contains("\r") || body.contains("\n"), id + " leaked CR/LF: " + body);
                assertTrue(out.endsWith(System.lineSeparator()), id + " lost its line terminator");
                assertEquals("user input  " + FORGED, body, id);
            }
        }
    }

    @Test
    void exceptionMessageIsSanitizedAndStackTraceKept() throws Exception {
        for (String file : new String[]{"application.yml", "application-iast.yml"}) {
            for (String key : new String[]{"console", "file"}) {
                Throwable t = new IllegalStateException("bad input\r\n" + FORGED,
                        new RuntimeException("cause\n" + FORGED));
                String out = render(file, key, "request failed", t);
                String id = file + " " + key;
                for (String line : out.split("\r?\n")) {
                    assertFalse(line.startsWith("2024-"), id + " has a forged line: " + line);
                }
                assertTrue(out.contains("java.lang.IllegalStateException: bad input " + FORGED), id + ": " + out);
                assertTrue(out.contains("\tat "), id + " lost the stack trace lines");
                assertTrue(out.lines().anyMatch(l -> l.startsWith("java.lang.IllegalStateException: bad input ")), id + " exception line is not at line start: " + out);
                assertTrue(out.contains("Caused by: java.lang.RuntimeException: cause " + FORGED), id + ": " + out);
                assertTrue(out.endsWith(System.lineSeparator()), id + " lost its line terminator");
            }
        }
    }
}

package com.checkmarx.flow.utils;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the message part of the text log patterns configured in application.yml
 * neutralizes CR/LF, so user supplied values cannot forge additional log lines.
 */
class LogPatternSanitizationTest {

    @Test
    void consoleAndFilePatternsStripCrLfFromMessage() throws Exception {
        Map<String, Object> yaml;
        try (InputStream in = Files.newInputStream(Paths.get("src/main/resources/application.yml"))) {
            yaml = new Yaml().load(in);
        }
        Map<?, ?> pattern = (Map<?, ?>) ((Map<?, ?>) yaml.get("logging")).get("pattern");
        for (String key : new String[]{"console", "file"}) {
            String full = (String) pattern.get(key);
            String messagePart = full.substring(full.indexOf("%replace("), full.indexOf("%n"));

            LoggerContext ctx = new LoggerContext();
            PatternLayout layout = new PatternLayout();
            layout.setContext(ctx);
            layout.setPattern(messagePart + "%n");
            layout.start();

            Logger logger = ctx.getLogger("test");
            LoggingEvent event = new LoggingEvent("x", logger, ch.qos.logback.classic.Level.INFO,
                    "user input\r\n2024-01-01 INFO forged line", null, null);
            String out = layout.doLayout(event);

            String body = out.substring(0, out.length() - System.lineSeparator().length());
            assertFalse(body.contains("\r") || body.contains("\n"), key + " pattern leaked CR/LF: " + body);
            assertTrue(out.endsWith(System.lineSeparator()), key + " pattern lost its line terminator");
            assertEquals("user input  2024-01-01 INFO forged line", body, key);
        }
    }
}

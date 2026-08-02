package dev.yogitha.incidentcopilot.monitoring;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * A real Logback appender capturing real application log lines into a bounded
 * in-memory ring buffer — this is the agent's {@code get_recent_application_logs}
 * tool. Not simulated log text: whatever the application actually logs (e.g.
 * TrafficGenerator's warnings about failed synthetic requests during chaos)
 * shows up here verbatim.
 */
@Component
public class LogRingBufferAppender extends AppenderBase<ILoggingEvent> {

    private static final int MAX_LINES = 200;
    private final Deque<String> buffer = new ArrayDeque<>();

    @PostConstruct
    public void register() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        setContext(context);
        start();
        context.getLogger(ch.qos.logback.classic.Logger.ROOT_LOGGER_NAME).addAppender(this);
    }

    @Override
    protected synchronized void append(ILoggingEvent event) {
        String line = String.format(
                "%s [%s] %s - %s", Instant.ofEpochMilli(event.getTimeStamp()), event.getLevel(), event.getLoggerName(), event.getFormattedMessage());
        buffer.addLast(line);
        while (buffer.size() > MAX_LINES) {
            buffer.removeFirst();
        }
    }

    public synchronized List<String> recentLines(int limit) {
        List<String> lines = new ArrayList<>(buffer);
        int fromIndex = Math.max(0, lines.size() - limit);
        return lines.subList(fromIndex, lines.size());
    }
}

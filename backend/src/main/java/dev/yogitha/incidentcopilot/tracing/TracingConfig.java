package dev.yogitha.incidentcopilot.tracing;

import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.logging.LoggingSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Same vendor-neutral OpenTelemetry choice as the other three portfolio
 * projects, reimplemented in Java here. Exported via the logging exporter
 * (real spans appear in application logs) — swapping to a real OTLP
 * collector is a one-line exporter change, same as the Python projects.
 */
@Configuration
public class TracingConfig {

    @Bean
    public Tracer tracer() {
        SdkTracerProvider tracerProvider = SdkTracerProvider.builder()
                .addSpanProcessor(SimpleSpanProcessor.create(LoggingSpanExporter.create()))
                .setResource(Resource.getDefault().toBuilder().put("service.name", "incident-copilot").build())
                .build();
        OpenTelemetrySdk sdk = OpenTelemetrySdk.builder().setTracerProvider(tracerProvider).build();
        return sdk.getTracer("incident-copilot");
    }
}

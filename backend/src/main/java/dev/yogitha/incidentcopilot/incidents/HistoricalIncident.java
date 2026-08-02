package dev.yogitha.incidentcopilot.incidents;

public record HistoricalIncident(
        String source, String id, String name, String status, String impact, String startedAt, String summary) {}

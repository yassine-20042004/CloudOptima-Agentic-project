package com.cloudoptima.agent.gemini;

import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.model.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Orchestrates the 4-agent FinOps Committee deliberation using the official
 * Google Gemini Interactions API (POST /v1/interactions) with structured JSON output.
 * Falls back cleanly to deterministic deliberation when no API key is configured.
 */
@Component
public class GeminiCommitteeOrchestratorClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiCommitteeOrchestratorClient.class);
    private static final String GENERATE_CONTENT_URL_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";
    private static final List<String> SUPPORTED_MODELS = List.of(
            "gemini-flash-lite-latest",
            "gemini-flash-latest",
            "gemini-3-flash-preview",
            "gemini-pro-latest"
    );

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final AtomicReference<String> apiKeyRef;
    private final AtomicReference<String> modelRef;
    private final AtomicBoolean enabledRef;
    private final int timeoutSeconds;

    public GeminiCommitteeOrchestratorClient(
            ObjectMapper objectMapper,
            @Value("${cloudoptima.gemini.api-key:}") String configuredApiKey,
            @Value("${cloudoptima.gemini.model:gemini-flash-lite-latest}") String configuredModel,
            @Value("${cloudoptima.gemini.enabled:true}") boolean enabled,
            @Value("${cloudoptima.gemini.timeout-seconds:30}") int timeoutSeconds
    ) {
        this.objectMapper = objectMapper;
        this.timeoutSeconds = Math.max(5, timeoutSeconds);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        String resolvedKey = firstNonBlank(
                configuredApiKey,
                System.getenv("GEMINI_API_KEY"),
                System.getenv("GOOGLE_API_KEY")
        );
        this.apiKeyRef = new AtomicReference<>(resolvedKey != null ? resolvedKey.trim() : "");
        this.modelRef = new AtomicReference<>(
                configuredModel != null && !configuredModel.isBlank() ? configuredModel.trim() : "gemini-flash-lite-latest"
        );
        this.enabledRef = new AtomicBoolean(enabled);
    }

    public boolean isReady() {
        return enabledRef.get() && hasApiKey();
    }

    public boolean hasApiKey() {
        String key = apiKeyRef.get();
        return key != null && !key.isBlank();
    }

    public String getModel() {
        return modelRef.get();
    }

    public Map<String, Object> getStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("enabled", enabledRef.get());
        status.put("configured", hasApiKey());
        status.put("active", isReady());
        status.put("model", modelRef.get());
        status.put("maskedKey", maskKey(apiKeyRef.get()));
        status.put("availableModels", SUPPORTED_MODELS);
        return status;
    }

    public Map<String, Object> updateConfig(String apiKey, String model, Boolean enabled) {
        if (apiKey != null && !apiKey.isBlank()) {
            apiKeyRef.set(apiKey.trim());
        }
        if (model != null && !model.isBlank()) {
            modelRef.set(model.trim());
        }
        if (enabled != null) {
            enabledRef.set(enabled);
        }
        log.info("Gemini Committee Orchestrator config updated: active={}, model={}", isReady(), modelRef.get());
        return getStatus();
    }

    public record GeminiDeliberationResult(
            List<CommitteeDiscussionMessage> messages,
            String executiveSummary,
            String modelUsed
    ) {}

    public Optional<GeminiDeliberationResult> orchestrateDeliberation(
            AnomalyDetectedEvent costSituation,
            AgentDecisionSession session,
            List<FinOpsPolicy> activePolicies,
            boolean policyAllowed,
            boolean humanApprovalRequired
    ) {
        if (!isReady()) {
            return Optional.empty();
        }

        String model = modelRef.get();
        try {
            String requestBody = buildGenerateContentPayload(
                    costSituation, session, activePolicies, policyAllowed, humanApprovalRequired
            );
            String endpoint = String.format(GENERATE_CONTENT_URL_TEMPLATE, model);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKeyRef.get())
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Gemini API returned HTTP {}: {}", response.statusCode(),
                        truncate(response.body(), 300));
                return Optional.empty();
            }

            String outputText = extractOutputText(response.body());
            if (outputText == null || outputText.isBlank()) {
                log.warn("Gemini API returned empty output text");
                return Optional.empty();
            }

            String resolvedModel = extractModelVersion(response.body(), model);
            return parseDeliberationJson(outputText, session.getCorrelationId(), resolvedModel, policyAllowed);
        } catch (Exception ex) {
            log.warn("Gemini Committee orchestration unavailable ({}); falling back to deterministic engine.",
                    ex.getMessage());
            return Optional.empty();
        }
    }

    private String buildGenerateContentPayload(
            AnomalyDetectedEvent costSituation,
            AgentDecisionSession session,
            List<FinOpsPolicy> activePolicies,
            boolean policyAllowed,
            boolean humanApprovalRequired
    ) throws Exception {
        String systemInstruction = """
                You are the Gemini AI Orchestrator for the CloudOptima Agentic FinOps Committee.
                You coordinate 4 specialized agents with constitutional separation of powers to deliberate a cloud cost optimization proposal:
                - Round 1: TELEMETRY_AGENT ("Cost & Telemetry Scout (Read-Only)") — validates cost anomaly, utilization, and savings evidence.
                - Round 2: ANALYSIS_AGENT ("Impact & Dependency Analyst") — evaluates blast radius, downstream dependencies, and operational risk.
                - Round 3: POLICY_GOVERNANCE_AGENT ("Constitutional Policy Guardian") — evaluates YAML guardrails and HITL approval rules.
                - Round 4: EXECUTION_AGENT ("Controlled Remediation Executor") — synthesizes readiness, snapshot plan, and execution authorization.

                Constitutional Rules (MUST obey):
                1. If policyAllowed is false, Round 3 (POLICY_GOVERNANCE_AGENT) and Round 4 (EXECUTION_AGENT) MUST have stance "REJECT".
                2. If policyAllowed is true and (humanApprovalRequired is true or executionMode is SUPERVISED), Round 3 and Round 4 should use "APPROVE_WITH_CONDITIONS" requiring human approval before execution.
                3. Keep each argument concise (2-3 concrete, FinOps-specific sentences referencing the actual resource, team, cost, savings, and blast radius).
                4. Return ONLY valid JSON matching the requested schema.
                """;

        List<String> policyNames = activePolicies == null ? List.of() : activePolicies.stream()
                .filter(p -> Boolean.TRUE.equals(p.getActive()))
                .map(p -> p.getPolicyName() + " [" + p.getYamlRule() + "]")
                .toList();

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("resourceId", session.getResourceId());
        context.put("provider", session.getProvider());
        context.put("resourceType", costSituation.getResourceType());
        context.put("team", session.getTeam());
        context.put("environment", session.getEnvironment());
        context.put("anomalyType", costSituation.getAnomalyType());
        context.put("severity", costSituation.getSeverity());
        context.put("actualMonthlyCostUsd", costSituation.getActualCost());
        context.put("expectedMonthlyCostUsd", costSituation.getExpectedCost());
        context.put("estimatedMonthlySavingsUsd", session.getEstimatedMonthlySavings());
        context.put("proposedAction", session.getProposedAction());
        context.put("executionMode", session.getExecutionMode() != null ? session.getExecutionMode().name() : "SUPERVISED");
        context.put("blastRadiusScore", session.getBlastRadiusScore());
        context.put("dependencyCount", session.getDependencyCount());
        context.put("analysisReasoning", session.getAnalysisReasoning());
        context.put("policyAllowed", policyAllowed);
        context.put("humanApprovalRequired", humanApprovalRequired);
        context.put("activePolicies", policyNames);

        String userPrompt = "Orchestrate the 4-round FinOps Committee deliberation for this cloud cost situation:\n"
                + objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(context);

        Map<String, Object> roundSchema = Map.of(
                "type", "object",
                "properties", Map.of(
                        "roundNumber", Map.of("type", "integer"),
                        "speakerAgent", Map.of("type", "string"),
                        "speakerTitle", Map.of("type", "string"),
                        "stance", Map.of("type", "string", "enum", List.of("APPROVE", "APPROVE_WITH_CONDITIONS", "CONCERN", "REJECT", "ABSTAIN")),
                        "argument", Map.of("type", "string"),
                        "proposedCondition", Map.of("type", "string"),
                        "confidenceScore", Map.of("type", "number")
                ),
                "required", List.of("roundNumber", "speakerAgent", "speakerTitle", "stance", "argument", "proposedCondition", "confidenceScore")
        );

        Map<String, Object> jsonSchema = Map.of(
                "type", "object",
                "properties", Map.of(
                        "executiveSummary", Map.of("type", "string"),
                        "rounds", Map.of("type", "array", "items", roundSchema)
                ),
                "required", List.of("executiveSummary", "rounds")
        );

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("systemInstruction", Map.of(
                "parts", List.of(Map.of("text", systemInstruction))
        ));
        payload.put("contents", List.of(Map.of(
                "role", "user",
                "parts", List.of(Map.of("text", userPrompt))
        )));
        payload.put("generationConfig", Map.of(
                "temperature", 0.3,
                "responseMimeType", "application/json",
                "responseSchema", jsonSchema
        ));

        return objectMapper.writeValueAsString(payload);
    }

    private String extractModelVersion(String rawResponse, String fallback) {
        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            String mv = root.path("modelVersion").asText("");
            return mv.isBlank() ? fallback : mv;
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String extractOutputText(String rawResponse) throws Exception {
        JsonNode root = objectMapper.readTree(rawResponse);
        JsonNode candidates = root.path("candidates");
        if (candidates.isArray() && !candidates.isEmpty()) {
            JsonNode parts = candidates.get(0).path("content").path("parts");
            if (parts.isArray()) {
                StringBuilder sb = new StringBuilder();
                for (JsonNode part : parts) {
                    if (part.path("thought").asBoolean(false)) {
                        continue;
                    }
                    if (part.has("text")) {
                        sb.append(part.path("text").asText());
                    }
                }
                if (!sb.isEmpty()) {
                    return sb.toString().trim();
                }
            }
        }
        return null;
    }

    private Optional<GeminiDeliberationResult> parseDeliberationJson(
            String jsonText,
            String correlationId,
            String model,
            boolean policyAllowed
    ) throws Exception {
        String cleaned = stripMarkdownFences(jsonText);
        JsonNode root = objectMapper.readTree(cleaned);
        JsonNode roundsNode = root.path("rounds");
        if (!roundsNode.isArray() || roundsNode.isEmpty()) {
            return Optional.empty();
        }

        List<CommitteeDiscussionMessage> messages = new ArrayList<>();
        int idx = 1;
        for (JsonNode r : roundsNode) {
            int roundNum = r.path("roundNumber").asInt(idx);
            String speaker = r.path("speakerAgent").asText("AGENT_" + roundNum);
            String title = r.path("speakerTitle").asText("FinOps Committee Agent");
            VoteType stance = parseVote(r.path("stance").asText("APPROVE_WITH_CONDITIONS"));
            // Enforce constitutional veto invariant regardless of LLM output
            if (!policyAllowed && (roundNum >= 3 || "POLICY_GOVERNANCE_AGENT".equals(speaker) || "EXECUTION_AGENT".equals(speaker))) {
                stance = VoteType.REJECT;
            }
            String argument = r.path("argument").asText("");
            String condition = r.path("proposedCondition").asText("");
            double confidence = Math.max(0.0, Math.min(1.0, r.path("confidenceScore").asDouble(0.90)));

            messages.add(CommitteeDiscussionMessage.builder()
                    .correlationId(correlationId)
                    .roundNumber(roundNum)
                    .speakerAgent(speaker)
                    .speakerTitle(title + " · Gemini AI")
                    .stance(stance)
                    .argument(argument)
                    .proposedCondition(condition)
                    .confidenceScore(Math.round(confidence * 100.0) / 100.0)
                    .timestamp(Instant.now())
                    .build());
            idx++;
        }

        String summary = root.path("executiveSummary").asText("");
        return Optional.of(new GeminiDeliberationResult(messages, summary, model));
    }

    private static VoteType parseVote(String raw) {
        if (raw == null) return VoteType.APPROVE_WITH_CONDITIONS;
        try {
            return VoteType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return VoteType.APPROVE_WITH_CONDITIONS;
        }
    }

    private static String stripMarkdownFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private static String maskKey(String key) {
        if (key == null || key.isBlank()) return "";
        if (key.length() <= 8) return "****";
        return key.substring(0, 4) + "…" + key.substring(key.length() - 4);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}

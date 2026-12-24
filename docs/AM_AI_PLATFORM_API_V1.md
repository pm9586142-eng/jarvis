# AM AI Independent Platform — Shared Backend & Sync Contract (`v1`)

Canonical versioned contract shared by **Android (`AMCoreEngine`)**, **Web App (`web/`)**, and the optional **Self-Hosted OpenJarvis Companion (`openjarvis_service/`)**.

## Versioning & Security Invariants
- **API Version Prefix**: `/api/v1/...` (legacy `/api/openjarvis/...` routes remain preserved for backward compatibility).
- **Authentication**: Cloud Firestore sync requires authenticated Firebase Auth (Google Sign-In via Credential Manager). Self-hosted companion endpoints use `Authorization: Bearer <OPENJARVIS_AUTH_TOKEN>` where configured.
- **No Secrets in Memory/Logs**: OTPs, passwords, API keys, CVVs, and raw screenshots must never be written to `/memories`, `/agentTasks`, or telemetry logs.
- **Model Ownership Distinction**: AM AI owns the orchestration, reasoning contract, memory schema, tool registry, and security policy. Local/self-hosted/cloud LLMs are pluggable engines—never falsely claimed as an AM AI-trained foundation model.

## Core Resources

### 1. Core Reasoning Request (`POST /api/v1/core/decide`)
```json
{
  "requestId": "dec_1234abcd",
  "input": "Open Chrome and search Kotlin coroutines",
  "language": "en",
  "autonomyLevel": 2,
  "routingPolicy": "LOCAL_FIRST",
  "budget": { "maxSteps": 12, "maxReplans": 2, "maxLatencyMs": 20000 }
}
```

### 2. Cross-Platform Agent Task Sync (`/users/{userId}/agentTasks/{taskId}`)
Matches `firestore.rules` and `firebase-blueprint.json` 1:1:
- `platform`: `"ANDROID" | "WEB"`
- `language`: `"en" | "hi" | "hi-en" | "hinglish"`
- `status`: `"IDLE" | "OBSERVING" | "UNDERSTANDING" | "PLANNING" | "VALIDATING" | "AWAITING_CLARIFICATION" | "AWAITING_CONFIRMATION" | "EXECUTING" | "PAUSED" | "PAUSED_BY_USER" | "VERIFYING" | "RECOVERING" | "SUCCEEDED" | "UNVERIFIED" | "FAILED" | "CANCELLED"`
- Required fields: `userId`, `platform`, `rawCommand`, `language`, `status`, `activeApp`, `resultSummary`, `stepsJson`, `stepCount`, `deleted`, `clientCreatedAtMillis`, `clientUpdatedAtMillis`, `createdAt`, `updatedAt`.

### 3. Unified Memory Schema (`/users/{userId}/memories/{memoryId}` & export `am-memory-export-v1`)
- Categories on device (Room v15 `unified_memories`): `SHORT_TERM`, `LONG_TERM`, `TASK`, `WORKFLOW`, `APP_CONTEXT`, `KNOWLEDGE`, `PREFERENCE`, `EXECUTION_HISTORY`.
- Cloud sync (existing hardened Firestore rules): `PREFERENCE`, `PROJECT`, `INSTRUCTION`, `TOPIC`, `DECISION`, `COMMAND`, `FACT`.
- Hybrid retrieval blends cosine similarity over `embeddingBlob` (pluggable `MemoryEmbedder`, default `am-local-ngram-v1-64`) with lexical matching, importance weighting, and TTL expiration filtering.

### 4. Autonomy Policy Levels
- `1` — **ASSISTED**: Suggest plans only; user executes every step.
- `2` — **CONFIRMED** *(default)*: Plan autonomously and execute after user confirmation.
- `3` — **CONTROLLED_AUTONOMY**: Permitted low-risk read/navigation steps auto-run; medium/high still ask.
- `4` — **ADVANCED_AUTONOMY**: Approved low/medium workflows run under continuous audit; high-risk, financial, and destructive actions always ask.

### 5. Tool Registry Metadata (`GET /api/v1/tools`)
Every tool exposes: `name`, `category`, `description`, `requiredParams`, `optionalParams`, `outputSchema`, `requiredPermissions`, `baseRisk`, `defaultTimeoutMs`, `verificationStrategy`, `errorHandling`, `usageStats`.

### 6. Model Runtime Health (`GET /api/v1/models/health`)
Every engine reports real measured state (`READY | UNCONFIGURED | UNAVAILABLE | COOLDOWN | PROBING | OPTED_OUT`), `ownershipNote`, `lastLatencyMs`, `activeModel`, and `lastProbedAt`.

## Manual Git Branching Commands (for local clone of `pm9586142-eng/jarvis`)
```bash
git checkout main && git pull origin main
git checkout -b backup/pre-independent-platform
git push -u origin backup/pre-independent-platform
git checkout -b feat/am-ai-independent-platform
```

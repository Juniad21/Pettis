# Pettis API

Stage details: Stage 2 in [vaccinations-api.md](vaccinations-api.md), Stage 3 in
[health-records-api.md](health-records-api.md). Errors always use `{"message": "...", "fieldErrors": {...}}`.

## Stage 5: AI Pet Assistant

Details: [assistant.md](assistant.md). Login required on every endpoint. Another user's pet id returns `404`.

| Method | Path | Body | Success | Errors |
| --- | --- | --- | --- | --- |
| GET | `/api/assistant/status` | - | `200 {aiConfigured, model}` | `401` |
| GET | `/api/assistant/history` | - | `200 [{id, role, content, petId, petName, fallback, createdAt}]` (last 50, oldest first) | `401` |
| POST | `/api/assistant/chat` | `{message (1-1000 chars), petId?}` | `200 {userMessage, reply}`; `reply.fallback=true` when offline tips were used | `400`, `401`, `404` |
| DELETE | `/api/assistant/history` | - | `204` | `401` |

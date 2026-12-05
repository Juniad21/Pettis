# AI Pet Assistant (Stage 5)

A chat page (`/assistant`) where a logged-in owner asks pet-care questions. Answers use the owner's saved pet
profiles (name, species, breed, age, care notes). The assistant uses Google Gemini when `GEMINI_API_KEY` is set
and **always** falls back to built-in offline tips, so it never breaks in a demo.

## What it does

- Chat with a history of your last 50 messages, stored per user.
- Pick "All my pets" or one pet; the answer is tailored to that pet.
- Emergencies (poison, choking, seizure, bleeding, collapse, cannot breathe) are answered with
  "contact a vet immediately" first.
- No prescription medicine doses. Replies in English or Bangla, matching the question.
- If Gemini is not configured, or fails (bad key, quota, timeout, blocked answer), the reply comes from offline
  tips and is marked `fallback: true` ("Offline tip" badge in the UI). The user always gets an answer.

## Endpoints

All need `Authorization: Bearer <JWT>`. Every query is scoped to the logged-in user.

| Method | Path | Body | Response |
| --- | --- | --- | --- |
| GET | `/api/assistant/status` | - | `200 {aiConfigured, model}` (never the key) |
| GET | `/api/assistant/history` | - | `200 [ChatMessageResponse]`, last 50, oldest first |
| POST | `/api/assistant/chat` | `{message, petId?}` | `200 {userMessage, reply}`; `400` validation; `404` pet not yours |
| DELETE | `/api/assistant/history` | - | `204`, deletes only your own messages |

`message` is required, at most 1000 characters. `ChatMessageResponse` is
`{id, role: "USER"|"ASSISTANT", content, petId, petName, fallback, createdAt}`.

## Data flow

```
assistant/page.js
   -> POST /api/assistant/chat            (AssistantController)
   -> AssistantService.chat()
        1. load the selected pet with findByIdAndOwner (404 if not yours) and all your pets
        2. take the last 10 messages as context (skips offline-tip replies, starts with a user turn)
        3. save the USER message
        4. GeminiService.generate(systemPrompt, history, question)
              -> POST {GEMINI_BASE_URL}/models/{GEMINI_MODEL}:generateContent   (key in x-goog-api-key header)
           on no key or any GeminiException -> OfflineTipsService.answer()  (fallback = true)
        5. save the ASSISTANT message
   <- {userMessage, reply}
```

Timeouts: 3 s connect, 20 s read. `maxOutputTokens` 600, `temperature` 0.6.

## Table `chat_messages`

Created automatically by Hibernate (`ddl-auto=update`).

| Column | Type | Notes |
| --- | --- | --- |
| `id` | bigint identity | primary key |
| `user_id` | bigint, not null | FK to `users`, `ON DELETE CASCADE`; indexed (`idx_chat_messages_user`) |
| `role` | varchar(20), not null | `USER` or `ASSISTANT` |
| `content` | text, not null | the message |
| `pet_id` | bigint, nullable | plain column, **no foreign key**, so deleting a pet never fails |
| `pet_name` | varchar(60) | snapshot of the pet's name at the time |
| `fallback` | boolean, not null | `true` when the reply came from offline tips |
| `created_at` | timestamptz, not null | set on insert |

## Turning on Gemini

1. Create a key at https://aistudio.google.com/apikey.
2. In `backend/.env` add:
   ```
   GEMINI_API_KEY=your-key
   GEMINI_MODEL=gemini-2.5-flash-lite
   ```
3. Restart the backend. The badge on the page changes from "Offline tips mode" to "AI on".

If replies show "Reason: Gemini model not found" or "Gemini rejected the API key", check the key, and if Google has
renamed or retired the model, set another model name in `GEMINI_MODEL` and restart.
The key is only sent in the `x-goog-api-key` header. It is never logged, returned or shown in error messages.

# Pet Communities, Group Discussions and Messaging (Module 2, Mashia)

Pet owners join pet-related communities, take part in group discussions and exchange private messages with other
pet owners to share experiences and pet-care information. The pages are under `/communities` ("Communities" in the
top navigation). Login is required everywhere. This feature is separate from the AI Pet Assistant (its
`chat_messages` table and `/api/assistant` endpoints are untouched) and from pet posts with photos and videos.

## What it does

- **Communities home** (`/communities`): search by name or description, topic filter chips, **Discover** and
  **My communities** tabs, cards with the topic badge, description, member and discussion counts and a
  **Join** button (or "Joined"). **Create community** opens a form (name 3-60, topic, description up to 500) that
  shows the same validation messages as the server. Friendly empty states for "no communities yet", "you have not
  joined any" and "no search results".
- **Community page** (`/communities/{id}`): name, topic, description, member count, creator and a **Join** or
  **Leave** button. The **Discussions** tab lists threads with pinned ones first (📌), then the most recently
  active, with reply counts, "active x min ago" and a 🔒 for locked threads. Members get **Start a discussion**.
  The **Members** tab lists everyone with their role; the OWNER gets a role menu (Member, Moderator, Make owner)
  and anyone can press **Message** to start a direct chat. The owner also sees **Delete**.
- **Thread page** (`/communities/threads/{threadId}`): the opening post, the replies oldest first (paged),
  relative timestamps and "edited" markers. Members reply in the box at the bottom; authors edit or delete their
  own replies inline; the OWNER and moderators get **Pin/Unpin**, **Lock/Unlock** and **Remove (moderator)** on any
  reply. A removed reply stays in place as **[removed]** without its author. A locked thread shows "This
  discussion is locked. New replies are turned off." instead of the reply box. Non-members can read everything and
  see a **Join community** button instead of the reply box.
- **Messages** (`/communities/messages`): a two-column messenger. Left: conversations, newest activity first,
  with the last message preview ("You: ..." for your own) and an unread badge. Right: the open chat with message
  bubbles in the same style as the AI assistant (yours in green on the right), "Seen" under your last read
  message, **Load older messages**, and a send box (Enter to send, Shift+Enter for a new line, max 1000).
  **New message** opens a people search by display name. The **⋯** menu blocks or unblocks the person. On small
  screens the list and the chat take turns.
- **Unread badge**: the "Messages" tab at the top of every Communities page shows the total unread count.

### Polling (no websockets)

- The open chat asks for new messages every **5 seconds** with `afterId` = the newest message on screen, so only
  new messages travel. New messages from the other person are marked read at once.
- The conversation list refreshes every **20 seconds**, the unread badge every **30 seconds** (and immediately after
  reading or sending).
- All polling pauses while the browser tab is hidden and catches up as soon as it is visible again.

## Tables

All created by Hibernate (`ddl-auto=update`) on the next backend start. Fallback script:
[sql/communities_schema.sql](sql/communities_schema.sql); demo rows: [sql/communities_seed.sql](sql/communities_seed.sql).

| Table | What it holds |
| --- | --- |
| `communities` | name (unique), slug (unique), description, topic, created_by_id, created_at |
| `community_members` | community_id, user_id (unique pair), role `OWNER`/`MODERATOR`/`MEMBER`, joined_at |
| `community_threads` | community_id, author_id, title, body (the opening post), pinned, locked, created_at, last_activity_at |
| `community_posts` | thread_id, author_id, body, created_at, edited_at, deleted (soft delete) |
| `direct_conversations` | user_a_id < user_b_id (unique pair), started_by_id, created_at, last_message_at |
| `direct_messages` | conversation_id, sender_id, body, created_at, read_at |
| `user_blocks` | blocker_id, blocked_id (unique pair), created_at |

Member counts, discussion counts, reply counts and unread counts are **counted by queries**, never stored, so they
cannot drift. Every foreign key is `ON DELETE CASCADE` (deleting a community removes its members, threads and
replies; deleting an account removes its memberships, posts, conversations and blocks), except
`communities.created_by_id`, which is `SET NULL`.

**Starter communities**: on startup `CommunitySeeder` creates 8 communities (Dog Lovers Bangladesh, Cat Corner,
Birds and Parrots, Rabbits and Small Pets, Aquarium Hobbyists, Pet Health and Nutrition, Training Tips, Adoption and
Rescue Stories), each with a pinned welcome thread, only when `communities` is empty and at least one account
exists. The first account (lowest id) is their creator and OWNER. No users or members are invented. With no
accounts it silently waits for the next start.

## Endpoints

Full table in [API.md](API.md#module-2-communities-and-messaging-mashia). Errors use the usual
`{message, fieldErrors}` body.

- Communities: `GET/POST /api/communities`, `GET /api/communities/{id}`, `POST /{id}/join`,
  `DELETE /{id}/leave[?transferTo=userId]`, `GET /{id}/members`, `PATCH /{id}/members/{userId}/role`,
  `DELETE /{id}[?confirm=true]`
- Discussions: `GET/POST /api/communities/{id}/threads`, `GET /api/threads/{threadId}`,
  `POST /api/threads/{threadId}/posts`, `PUT/DELETE /api/posts/{postId}`, `PATCH /api/threads/{threadId}/pin`,
  `PATCH /api/threads/{threadId}/lock`
- Messages: `GET/POST /api/messages/conversations`, `GET/POST /api/messages/conversations/{id}/messages`,
  `PATCH /api/messages/conversations/{id}/read`, `GET /api/messages/unread-count`, `GET /api/messages/users?query=`,
  `POST/DELETE /api/messages/block/{userId}`

No `SecurityConfig` change was needed: everything falls under `anyRequest().authenticated()`.

## Roles and permissions

| Action | Anyone logged in | MEMBER | MODERATOR | OWNER |
| --- | --- | --- | --- | --- |
| Browse communities, read threads and members | ✓ | ✓ | ✓ | ✓ |
| Join | ✓ (if not a member) | | | |
| Start a thread, reply | | ✓ | ✓ | ✓ |
| Edit or delete own replies | | ✓ | ✓ | ✓ |
| Remove anyone's reply, pin, lock | | | ✓ | ✓ |
| Change roles, hand over ownership, delete the community | | | | ✓ |

- The creator becomes the **OWNER**. There is always exactly one.
- A member or moderator leaves freely. The **owner cannot leave** while other members exist unless they hand the
  community to a member (`transferTo`), and cannot leave at all as the only member: the page explains this and
  offers **Delete** instead. So a community never ends up without an owner and no cleanup job is needed.
- Role change: `MODERATOR` or `MEMBER`; `OWNER` hands over ownership (the old owner becomes a moderator). The
  owner cannot change their own role.
- Delete: owner only; while other members remain the request needs `confirm=true` (the page asks first).
- A **locked** thread takes no new replies and no edits, from anyone (moderators can unlock it). Removing replies
  still works.
- Permission problems are `403` with a clear message (communities are public, so they exist for everyone). A
  conversation you are not part of is `404`, like anything else you may not see.

## Privacy rules

- Users appear **only as `{id, displayName}`** (the account's full name). No response DTO has an email, phone,
  password hash or ntfy topic field; a unit test checks every record in `CommunityDtos` and `MessagingDtos` and
  another serialises real responses and looks for the users' emails, phones and hashes.
- The people search (`GET /api/messages/users`) matches **display names only** (searching an email or phone finds
  nothing), needs at least 2 characters, returns at most 10 people and never the caller.
- A removed reply hides its author as well as its text.
- **Blocking**: if B blocks A, A's messages to B are refused with the generic `403 "Message could not be
  delivered"` and are not stored. A is never told about the block: A's conversation list looks the same and
  nothing says "blocked". B sees the conversation marked "Blocked" with an **Unblock** button and must unblock
  before writing to A (`409`). Blocking someone you have never chatted with works from the people search.
- A conversation started without any message only appears in the starter's list, so nobody sees an empty chat
  someone opened and abandoned.
- Supabase: the schema script enables row level security (no policies) on all seven tables so Supabase's public
  REST API cannot read private messages; the backend connects as the table owner and is not affected.

## Rate limits (in memory, per user)

| Limit | Answer |
| --- | --- |
| 30 direct messages per minute | `429 "You are sending messages too quickly (at most 30 per minute). Please wait a moment and try again."` |
| 5 new discussion threads per hour (across all communities) | `429 "You have started 5 discussions in the last hour. Please wait a little before starting another one."` |

Refused attempts are not counted. The limits reset when the backend restarts (a spam brake, not a security
boundary), the same as the other in-memory limiters in the project.

## Code

- Backend: `model/Community*.java`, `model/Direct*.java`, `model/UserBlock.java`; repositories
  `Community*Repository`, `Direct*Repository`, `UserBlockRepository`, `CommunityUserRepository` (read-only user
  lookups, so `UserRepository` is untouched); `dto/CommunityDtos.java`, `dto/MessagingDtos.java`; services
  `CommunityService`, `DiscussionService`, `MessagingService`, `CommunitySeeder`, `CommunitySupport`,
  `CommunityRateLimiter` (+ `DirectMessageRateLimiter`, `CommunityThreadRateLimiter`); controllers
  `CommunityController`, `DiscussionController`, `MessagingController`; `exception/CommunityFieldException` and
  `CommunityExceptionHandler` (field errors and bad query parameters, only for these three controllers).
- Frontend: `src/app/(app)/communities/**`, `src/components/communities/*`, `src/lib/communityFormat.js`, and
  one line in `src/components/navItems.js`.
- Tests: `backend/src/test/java/com/pettis/CommunityUnitTests.java` with the in-memory `CommunityFakes`.

## How to test by hand

Use two accounts: **A** in a normal window and **B** in an incognito window (both at `http://localhost:3000`).

1. Restart the backend once so Hibernate creates the tables. In Supabase (Table Editor) check that
   `communities`, `community_members`, `community_threads`, `community_posts`, `direct_conversations`,
   `direct_messages` and `user_blocks` exist. If the database already had accounts, the 8 starter communities
   are there too.
2. **A**: Communities → **Create community** (try a 2-letter name first to see the validation message, then an
   existing name to see "already exists"). A lands on the new community as Owner.
3. **B**: Communities → search for the name (or pick its topic chip) → **Join**. The card switches to "Joined" and
   the member count goes up.
4. **B**: open the community → **Start a discussion** → title and text → **Start discussion**.
5. **A**: open the thread and reply. Then **📌 Pin**: back on the community page the thread is first with a pin.
6. **B**: reply in the thread. **A** (owner): **Remove (moderator)** on B's reply → it becomes **[removed]**
   for both after a reload.
7. **A**: **🔒 Lock**. **B**: reload the thread: the reply box is replaced by "This discussion is locked. New
   replies are turned off." (If B had the page open and presses Post reply, the same message appears.)
8. **A**: Communities → **Messages** → **New message** → type 2+ letters of B's name → pick B → send "Hi".
9. **B**: within 30 seconds the **Messages** tab shows a red unread badge; open it: the conversation is bold with
   a count. Open the chat (the badge clears), reply. A sees the reply within 5 seconds and "Seen" under "Hi".
10. **A**: **⋯** → **Block B**. The chat shows "You blocked B" with **Unblock**.
11. **B**: send another message: it shows "Message could not be delivered" and does not appear for A. Nothing on
    B's screen says "blocked".
12. **A**: **Unblock**; B's next message arrives normally.
13. Extra checks: B tries **Leave** (works); A tries **Leave** while B is a member (asked to choose a new owner);
    send 31 messages within a minute (the 31st gets the "too quickly" message); start 6 threads within an hour
    (the 6th is refused).

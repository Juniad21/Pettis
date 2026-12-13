# Pet Posts and Interactions (Module 2, Pronoy Paul, 23201381)

Assignment 01 requirement: *"Pet owners can publish posts containing photographs, videos, and descriptions of their
pets and interact with posts shared by other users."*

Logged-in users share posts with up to six photos or one video plus photos, a caption, an optional pet and a few
tags. Everyone logged in sees the feed and can like, save (bookmark), comment on, share (copy link) and report
posts. The page is **Pet Posts** in the top navigation (`/posts`).

This feature is separate from the Communities discussions (Mashia), which have their own `community_posts` table
and `/api/posts/{postId}` endpoints. That is why the API here lives under **`/api/pet-posts`**.

## What a user can do

| Who | Can |
| --- | --- |
| Any logged-in user | See the feed (filter by species, tag, caption search; tabs All / My posts / Saved), open a post, like and unlike, save and unsave, comment, edit and delete their own comments, report someone else's post once, copy a post's link |
| The post's author | Everything above, plus edit the caption, tags and media of the post at any time, delete the post (soft), and delete any comment on it |

## Files

| Layer | Files |
| --- | --- |
| Entities | `model/PetPost`, `PostMedia`, `PostLike`, `PostComment`, `PostSave`, `PostReport`, enums `PostMediaType` (IMAGE, VIDEO), `PostReportReason`, `PostVisibility` (PUBLIC) |
| Repositories | `PetPostRepository`, `PostMediaRepository`, `PostLikeRepository`, `PostCommentRepository`, `PostSaveRepository`, `PostReportRepository` |
| Services | `PostService` (posts, feed, views), `PostMediaService` (upload checks and storage), `InteractionService` (likes, saves, comments, reports, notifications), `PostRateLimiter` |
| Web | `controller/PostController`, `dto/PetPostDtos`, `exception/PostFieldException`, `exception/PostExceptionHandler` (scoped to `PostController`) |
| Tests | `PostUnitTests`, `PostFakes` (plain JUnit, in-memory fakes, no database or network) |
| Frontend | `app/(app)/posts/` (feed, `new`, `[id]`, `[id]/edit`), `components/posts/` (`PostCard`, `MediaCarousel`, `PostForm`, `CommentItem`, `ReportDialog`, `AuthorAvatar`), `lib/postFormat.js` |
| SQL (reference only) | `docs/sql/posts_schema.sql`, `docs/sql/posts_seed.sql` |

The only edits to shared files are one line in `frontend/src/components/navItems.js` and a section appended to
`docs/API.md`. `PhotoStorageService`, `SecurityConfig`, `GlobalExceptionHandler` and `application.properties` are
unchanged.

## Tables

Hibernate creates them on startup (`ddl-auto=update`). `docs/sql/posts_schema.sql` is the same schema for reading
or for creating the tables by hand; it also enables row level security like the other feature scripts.

| Table | Columns | Notes |
| --- | --- | --- |
| `pet_posts` | id, author_id, pet_id, caption (2000), pet_name (60), species (40), tags (130), visibility, created_at, updated_at, deleted | `pet_id` is optional and must be the author's own pet; its name and species are copied onto the post. Without a pet, pet name and species are free text. Tags are stored comma separated (`walk,puppy`). Soft delete. Deleting the pet sets `pet_id` to NULL and keeps the post. |
| `post_media` | id, post_id, type (IMAGE/VIDEO), url, public_id, position, created_at | `public_id` is set for Cloudinary files, NULL for local ones. `position` is the display order. |
| `post_likes` | id, post_id, user_id, active, created_at | Unique (post_id, user_id). Unliking sets `active = false`, so the author is notified only for a user's first like ever. |
| `post_comments` | id, post_id, author_id, body (500), created_at, edited_at, deleted | Soft delete, shown as `[removed]` without an author. |
| `post_saves` | id, post_id, user_id, created_at | Unique (post_id, user_id). Unsaving deletes the row. |
| `post_reports` | id, post_id, reporter_id, reason, note (300), created_at | Unique (post_id, reporter_id). Never deleted. |

Like, comment and report counts are **never stored**: they are counted with grouped queries, one query per kind for
a whole page of posts (no N+1). Every read that needs a relation uses `join fetch`, because `open-in-view` is off.

## Endpoints

All need the JWT (`Authorization: Bearer ...`); the existing `anyRequest().authenticated()` rule already covers them,
so `SecurityConfig` did not change. Errors use the shared `{"message", "fieldErrors"}` format. The full table with
bodies and status codes is in [API.md](API.md#module-2-pet-posts-pronoy).

| Method | Path | What |
| --- | --- | --- |
| GET | `/api/pet-posts?species=&tag=&q=&mine=&saved=&page=&size=` | Feed, newest first, with filters |
| GET | `/api/pet-posts/mine` | The caller's posts |
| GET | `/api/pet-posts/saved` | Posts the caller saved |
| POST | `/api/pet-posts/media` | Upload one photo or video, returns `{type, url, publicId}` |
| POST | `/api/pet-posts` | Create a post (JSON, with already uploaded media) |
| GET | `/api/pet-posts/{id}` | One post |
| PUT | `/api/pet-posts/{id}` | Edit caption, tags and (optionally) media |
| DELETE | `/api/pet-posts/{id}` | Soft delete |
| POST | `/api/pet-posts/{id}/like` | Toggle like |
| POST | `/api/pet-posts/{id}/save` | Toggle save |
| GET | `/api/pet-posts/{id}/comments` | Comments, oldest first, paged |
| POST | `/api/pet-posts/{id}/comments` | Add a comment |
| PUT | `/api/pet-posts/comments/{commentId}` | Edit own comment |
| DELETE | `/api/pet-posts/comments/{commentId}` | Delete own comment, or any comment on your post |
| POST | `/api/pet-posts/{id}/report` | Report a post |

## Media limits and how uploads work

| | Allowed types | Max size | Per post |
| --- | --- | --- | --- |
| Photos | JPG, PNG, WEBP (`image/jpeg`, `image/png`, `image/webp`) | 5 MB each | up to 6 items in total |
| Video | MP4, WEBM (`video/mp4`, `video/webm`) | 25 MB | at most 1 |

A post needs a caption. It may have no media only if the caption has at least 10 characters.

Uploading is two steps, like the pet photo on the Smart Pet ID form:

1. The page uploads each file to `POST /api/pet-posts/media` as soon as it is added (with a progress bar).
2. Saving the post sends JSON with the returned `{type, url, publicId}` of each file.

The server checks every file itself: the content type must be one of the five above, the size must be within the
limit (the declared `Content-Length` and the real number of bytes), and the first bytes must match the type (a
renamed HTML or EXE file is refused). On create and update, every media URL must point at a file this server stored
(the configured Cloudinary account, or this backend's `/uploads/` folder with a matching extension), so a post
cannot embed arbitrary external links.

**Why a raw body?** `application.properties` limits multipart uploads to 5 MB (for the existing pet photos) and was
not changed. The page therefore sends each file as the raw request body with the file's own `Content-Type`, which
the multipart limit does not apply to; the 25 MB video limit is enforced by `PostMediaService` itself. A multipart
`file` field is still accepted for photos up to 5 MB.

**With Cloudinary configured** (`CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`, the same
keys as the pet photos): `PostMediaService` uses the same signed upload as `PhotoStorageService` (SHA-1 of the
sorted parameters plus the API secret), to `image/upload` or `video/upload`, in the folder
`{CLOUDINARY_FOLDER}/posts` (by default `pettis/pets/posts`). Photo URLs get an `c_limit,w_1600,h_1600,q_auto,f_auto`
delivery transformation; the `public_id` is stored.

**Without Cloudinary** (or if Cloudinary fails): the file is saved in the backend's local uploads folder
(`UPLOAD_DIR`, default `uploads`) with a random name and served from `/uploads/...`, exactly like the pet photo
fallback. Video seeking works because Spring serves these files with range requests.

When the author removes a photo or video while editing, its `post_media` row is deleted. The stored file is left in
place: uploads are not tied to an owner, so deleting the file could break another post using the same URL.

## Report auto-hide rule

* A user can report a post once (`409` the second time) and never their own post (`400`).
* When a post has **3 or more reports** (from 3 different users, guaranteed by the unique key), it disappears from
  the feed, the Saved tab, search and direct links for everyone except its author. For them it is a `404`, exactly
  like a deleted post, and they can no longer like, save, comment on or report it.
* The author still sees it in the feed and under My posts, marked **Under review**.
* This is only a filter in the queries. No post, report or comment is deleted. There is no moderator screen yet;
  to restore a post, delete its rows from `post_reports` in the database.

## Privacy rules

* Users appear only as `{id, displayName}` (the account's full name). No response contains an email, phone number,
  password hash or ntfy topic; a unit test checks every DTO record and the JSON of real responses.
* The pet's owner phone and other `pets` columns are never returned; only the pet's id, name and species are copied.
* Notifications go to the post author's own private ntfy topic (the same `NotificationService` the SOS board and the
  QR scan alerts use), with the other user's first name only. Never for the author's own likes or comments.
  A failed notification is only logged and never blocks the like or the comment.

## Rate limits

Per user, sliding one-hour window, in memory (the same pattern as `NearbyRateLimiter`, so they reset when the
backend restarts; they are a spam brake, not a security boundary). A refused request does not use up the quota.

| Action | Limit | Message (`429`) |
| --- | --- | --- |
| New posts | 10 per hour | "You can share at most 10 posts per hour. Please try again later." |
| Comments | 60 per hour | "You are commenting too quickly (at most 60 comments per hour). Please try again later." |
| Media uploads | 60 per hour | "You can upload at most 60 photos or videos per hour. Please try again later." |

## Testing by hand

Use two accounts, A in a normal window and B in a private (incognito) window, both at `http://localhost:3000`.

1. A: **Pet Posts → Create post**, pick a pet (or type a name and species), write a caption, add two photos by drag
   and drop, wait for both progress bars, **Share post**.
2. B: the post is at the top of **All**. Like it (the heart fills at once) and save it; it now shows under **Saved**.
3. B: open the post, add a comment.
4. A: subscribe to the ntfy topic shown on the dashboard to see the "liked your post" and "commented on your post" notifications,
   or open the post and see B's comment. Delete B's comment: it shows as `[removed]`.
5. B: three-dot menu → **Report post** → choose a reason → send. Open the menu again: it says "You reported this";
   a second report through the API gets `409`.
6. Two more accounts (C, D) report the post too. B, C and D no longer see it (direct link says "Post not found");
   A still sees it with **Under review**.
7. A: create a post with an MP4 or WEBM video under 25 MB; it plays inline with controls.
8. Try a GIF, a PDF, a photo over 5 MB or a video over 25 MB: the form explains the problem before uploading, and
   the server refuses the same files with a clear `fieldErrors.file` message if sent directly.
9. In Supabase, **Table Editor** lists `pet_posts`, `post_media`, `post_likes`, `post_comments`, `post_saves` and
   `post_reports` after the backend has started once.

Automated: `PostUnitTests` (in the normal `mvn test` run) covers the caption, media, upload type, size and content
checks; the pet ownership rule; like and save toggles and counts; notifications; comment edit and delete permissions
and the `[removed]` placeholder; the 3-report rule; `404` for hidden posts; report rules; rate limits; and privacy.

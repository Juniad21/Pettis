-- Pettis Module 2: Pet Posts and Interactions (Pronoy) - demo data (PostgreSQL / Supabase)
--
-- Adds a few text posts (no media: no files are invented), one like, one save and one comment, so the feed is not
-- empty in a demo. Normally you do not need this file: create posts in the app instead.
--
-- * No hardcoded ids: authors are the first and second accounts (SELECT ... ORDER BY id), and the first post uses
--   the first account's oldest pet when it has one (name and species are copied, like the backend does).
--   Interactions from the second account are only added when a second account exists.
-- * Safe to run twice: a post is skipped when the same author already has a post with the same caption, and the
--   like, save and comment when they are already there.
-- * With no users at all nothing is inserted (no error).
-- * Needs the tables: start the backend once (Hibernate creates them) or run posts_schema.sql first.
-- * DO NOT run this against a database you care about without checking it first.
--
--   psql:  \c pettis
--          \i 'D:/pettis/docs/sql/posts_seed.sql'

-- ---------- a post by the first account, about their oldest pet if they have one ----------

WITH author AS (
    SELECT id FROM users ORDER BY id LIMIT 1
), pet AS (
    SELECT p.id, p.name, p.species FROM pets p JOIN author a ON p.owner_id = a.id ORDER BY p.id LIMIT 1
)
INSERT INTO pet_posts (author_id, pet_id, caption, pet_name, species, tags, visibility, created_at, deleted)
SELECT a.id, pet.id,
       'Our first post on Pettis! Morning walk done, now it is nap time.',
       pet.name, pet.species, 'walk,nap', 'PUBLIC', now() - interval '2 hours', FALSE
FROM author a LEFT JOIN pet ON TRUE
WHERE NOT EXISTS (SELECT 1 FROM pet_posts x WHERE x.author_id = a.id
                  AND x.caption = 'Our first post on Pettis! Morning walk done, now it is nap time.');

-- ---------- a post by the second account (only if there is one) ----------

WITH author AS (
    SELECT id FROM users ORDER BY id OFFSET 1 LIMIT 1
)
INSERT INTO pet_posts (author_id, pet_id, caption, pet_name, species, tags, visibility, created_at, deleted)
SELECT a.id, NULL,
       'Does anyone else''s cat sleep in the sink when it gets hot? Tips to keep pets cool this summer welcome.',
       NULL, 'Cat', 'summer,tips', 'PUBLIC', now() - interval '1 hour', FALSE
FROM author a
WHERE NOT EXISTS (SELECT 1 FROM pet_posts x WHERE x.author_id = a.id
                  AND x.caption LIKE 'Does anyone else''s cat sleep in the sink%');

-- ---------- the second account likes, saves and comments on the first post ----------

WITH first_post AS (
    SELECT p.id FROM pet_posts p
    WHERE p.caption = 'Our first post on Pettis! Morning walk done, now it is nap time.'
    ORDER BY p.id LIMIT 1
), fan AS (
    SELECT id FROM users ORDER BY id OFFSET 1 LIMIT 1
)
INSERT INTO post_likes (post_id, user_id, active, created_at)
SELECT fp.id, f.id, TRUE, now() - interval '90 minutes'
FROM first_post fp CROSS JOIN fan f
WHERE NOT EXISTS (SELECT 1 FROM post_likes l WHERE l.post_id = fp.id AND l.user_id = f.id);

WITH first_post AS (
    SELECT p.id FROM pet_posts p
    WHERE p.caption = 'Our first post on Pettis! Morning walk done, now it is nap time.'
    ORDER BY p.id LIMIT 1
), fan AS (
    SELECT id FROM users ORDER BY id OFFSET 1 LIMIT 1
)
INSERT INTO post_saves (post_id, user_id, created_at)
SELECT fp.id, f.id, now() - interval '90 minutes'
FROM first_post fp CROSS JOIN fan f
WHERE NOT EXISTS (SELECT 1 FROM post_saves s WHERE s.post_id = fp.id AND s.user_id = f.id);

WITH first_post AS (
    SELECT p.id FROM pet_posts p
    WHERE p.caption = 'Our first post on Pettis! Morning walk done, now it is nap time.'
    ORDER BY p.id LIMIT 1
), fan AS (
    SELECT id FROM users ORDER BY id OFFSET 1 LIMIT 1
)
INSERT INTO post_comments (post_id, author_id, body, created_at, deleted)
SELECT fp.id, f.id, 'So sweet! Welcome to Pettis.', now() - interval '80 minutes', FALSE
FROM first_post fp CROSS JOIN fan f
WHERE NOT EXISTS (SELECT 1 FROM post_comments c WHERE c.post_id = fp.id AND c.author_id = f.id
                  AND c.body = 'So sweet! Welcome to Pettis.');

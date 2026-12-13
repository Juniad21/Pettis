-- Pettis Module 2: Pet Communities (Mashia) - demo data (PostgreSQL / Supabase)
--
-- Adds the same 8 starter communities the backend's CommunitySeeder creates on startup, each with its owner
-- membership and a pinned welcome thread, plus one example reply. Normally you do not need this file: the backend
-- seeds the communities by itself when the communities table is empty and at least one account exists.
--
-- * No hardcoded ids: the owner is the first account (SELECT ... ORDER BY id LIMIT 1), like CommunitySeeder.
--   The example reply is written by the second account and only if one exists; it also joins that user to
--   "Cat Corner" as a MEMBER (a real account, no invented users).
-- * Safe to run twice: a community is skipped when its name already exists, a membership, thread or reply when it
--   is already there.
-- * With no users at all nothing is inserted (no error).
-- * Needs the tables: start the backend once (Hibernate creates them) or run communities_schema.sql first.
-- * DO NOT run this against a database you care about without checking it first.
--
--   psql:  \c pettis
--          \i 'D:/pettis/docs/sql/communities_seed.sql'

-- ---------- communities, created by the first account ----------

WITH owner AS (
    SELECT id FROM users ORDER BY id LIMIT 1
), seed (name, slug, topic, description) AS (
    VALUES
    ('Dog Lovers Bangladesh', 'dog-lovers-bangladesh', 'DOGS',
     'For dog owners across Bangladesh: deshi dogs and every breed. Share walks, food that works in our climate, vet recommendations by area and stories about your best friend.'),
    ('Cat Corner', 'cat-corner', 'CATS',
     'A friendly corner for cat parents: litter training, indoor enrichment, grooming, feeding and the funny things our cats do.'),
    ('Birds and Parrots', 'birds-and-parrots', 'BIRDS',
     'Budgies, cockatiels, lovebirds, mynas and parrots. Talk about cages, safe foods, taming, talking and keeping birds healthy.'),
    ('Rabbits and Small Pets', 'rabbits-and-small-pets', 'SMALL_PETS',
     'Rabbits, guinea pigs, hamsters and other small companions. Housing, hay and diet, handling and finding vets who treat small animals.'),
    ('Aquarium Hobbyists', 'aquarium-hobbyists', 'FISH_AND_AQUARIUM',
     'Freshwater and marine tanks, water quality, cycling, plants and fish health. Beginners and experienced fishkeepers both welcome.'),
    ('Pet Health and Nutrition', 'pet-health-and-nutrition', 'HEALTH_AND_NUTRITION',
     'Everyday health, vaccinations, parasite prevention and balanced diets for all pets. Shared experience only: always confirm medical decisions with a vet.'),
    ('Training Tips', 'training-tips', 'TRAINING',
     'Positive-reinforcement training for dogs, cats and more: house training, recall, leash manners, socialisation and solving problem behaviour.'),
    ('Adoption and Rescue Stories', 'adoption-and-rescue-stories', 'ADOPTION_AND_RESCUE',
     'Adoption journeys, rescue work and advice for welcoming a rescued animal home. Celebrate happy endings and help new adopters settle in.')
)
INSERT INTO communities (name, slug, description, topic, created_by_id, created_at)
SELECT s.name, s.slug, s.description, s.topic, o.id, now()
FROM seed s CROSS JOIN owner o
WHERE NOT EXISTS (SELECT 1 FROM communities c WHERE lower(c.name) = lower(s.name) OR c.slug = s.slug);

-- ---------- the creator is the OWNER of each ----------

INSERT INTO community_members (community_id, user_id, role, joined_at)
SELECT c.id, c.created_by_id, 'OWNER', c.created_at
FROM communities c
WHERE c.slug IN ('dog-lovers-bangladesh', 'cat-corner', 'birds-and-parrots', 'rabbits-and-small-pets',
                 'aquarium-hobbyists', 'pet-health-and-nutrition', 'training-tips', 'adoption-and-rescue-stories')
  AND c.created_by_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM community_members m WHERE m.community_id = c.id AND m.user_id = c.created_by_id);

-- ---------- one pinned welcome thread each ----------

WITH seed (slug, title, body) AS (
    VALUES
    ('dog-lovers-bangladesh', 'Welcome! Introduce yourself and your dog',
     'Tell us your dog''s name, age and what they love most. Tips for keeping dogs cool in the summer heat and calm during monsoon storms are always welcome.'),
    ('cat-corner', 'Welcome to Cat Corner',
     'Say hello and share a little about your cat. What is one thing you wish you had known when you first brought a cat home?'),
    ('birds-and-parrots', 'Welcome, bird keepers',
     'Which birds do you keep and how did you set up their cage or aviary? Please share safe-food lists and signs of illness that others should watch for.'),
    ('rabbits-and-small-pets', 'Welcome! Show us your small pets',
     'Introduce your rabbit, guinea pig or hamster. What does a normal day of food and play look like for them?'),
    ('aquarium-hobbyists', 'Welcome! Share your tank setup',
     'Post your tank size, filter, fish and plants. If you are just starting, ask about cycling a new tank before adding fish.'),
    ('pet-health-and-nutrition', 'Welcome: how to ask a good health question',
     'Include your pet''s species, age, weight and what you have noticed. Remember that advice here is from other owners, not vets. In an emergency, contact a vet right away.'),
    ('training-tips', 'Welcome! What are you working on?',
     'Share the skill you are teaching right now and what has worked so far. Short, kind, reward-based sessions work best.'),
    ('adoption-and-rescue-stories', 'Welcome! Share your adoption story',
     'How did your rescued pet come into your life? Tips for the first weeks after adoption help new adopters a lot.')
)
INSERT INTO community_threads (community_id, author_id, title, body, pinned, locked, created_at, last_activity_at)
SELECT c.id, c.created_by_id, s.title, s.body, TRUE, FALSE, c.created_at, c.created_at
FROM seed s
JOIN communities c ON c.slug = s.slug
WHERE c.created_by_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM community_threads t WHERE t.community_id = c.id AND t.title = s.title);

-- ---------- the second account joins Cat Corner and replies (skipped with fewer than 2 accounts) ----------

WITH second_user AS (
    SELECT id FROM users ORDER BY id OFFSET 1 LIMIT 1
)
INSERT INTO community_members (community_id, user_id, role, joined_at)
SELECT c.id, u.id, 'MEMBER', now()
FROM communities c CROSS JOIN second_user u
WHERE c.slug = 'cat-corner'
  AND NOT EXISTS (SELECT 1 FROM community_members m WHERE m.community_id = c.id AND m.user_id = u.id);

WITH second_user AS (
    SELECT id FROM users ORDER BY id OFFSET 1 LIMIT 1
), welcome AS (
    SELECT t.id
    FROM community_threads t JOIN communities c ON c.id = t.community_id
    WHERE c.slug = 'cat-corner' AND t.title = 'Welcome to Cat Corner'
)
INSERT INTO community_posts (thread_id, author_id, body, created_at, edited_at, deleted)
SELECT w.id, u.id,
       'Hello everyone! I wish I had known how much cats love vertical space. A simple shelf by the window made a huge difference.',
       now(), NULL, FALSE
FROM welcome w CROSS JOIN second_user u
WHERE NOT EXISTS (SELECT 1 FROM community_posts p WHERE p.thread_id = w.id AND p.author_id = u.id);

UPDATE community_threads t
SET last_activity_at = p.created_at
FROM community_posts p
WHERE p.thread_id = t.id
  AND t.title = 'Welcome to Cat Corner'
  AND p.created_at > t.last_activity_at;

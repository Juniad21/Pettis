-- Pettis Module 2: Emergency SOS Requests - demo data (PostgreSQL / Supabase)
--
-- Adds 4 example SOS requests to the demo pets of junaid@pettis.test (created by seed-demo-data.ps1):
--   Bruno (dog), Mishti (cat), Coco (bird).
--   One OPEN (critical poisoning), one ACKNOWLEDGED, one RESOLVED and one CANCELLED, so the owner has
--   2 active requests and can still send 1 more before the limit of 3.
--
-- * No hardcoded ids: pets are found by the owner's email and the pet name (SELECT ... JOIN), and the
--   pet snapshot (name, species, breed, age) and the contact phone are copied from the pets row.
-- * Safe to run twice: a row is skipped when the same pet already has a request with the same description.
-- * If the user or a pet does not exist, its rows are simply not inserted (no error).
-- * Needs the sos_requests table: start the backend once (Hibernate creates it) or run
--   sos_requests_schema.sql first.
-- * DO NOT run this against a database you care about without checking the owner email first.
--
--   psql:  \c pettis
--          \i 'D:/pettis/docs/sql/sos_requests_seed.sql'

WITH seed (owner_email, pet_name, assistance_type, urgency, status, description, incident_address,
           latitude, longitude, landmark, responder_note, age_hours) AS (
    VALUES
    ('junaid@pettis.test', 'Bruno', 'POISONING', 'CRITICAL', 'OPEN',
     'Bruno ate most of a chocolate bar about 20 minutes ago. He is restless, panting and has vomited once.',
     'House 12, Road 5, Dhanmondi, Dhaka', 23.74610, 90.37420, 'Opposite the Road 5 mosque',
     NULL, 1),

    ('junaid@pettis.test', 'Mishti', 'INJURY_FIRST_AID', 'HIGH', 'ACKNOWLEDGED',
     'Mishti cut her front paw on broken glass on the balcony. Bleeding has slowed with pressure but she will not put weight on it.',
     'Flat 4B, Gulshan Avenue, Gulshan 1, Dhaka', 23.78060, 90.41670, NULL,
     'Called Gulshan Animal Hospital, they are expecting us within the hour.', 5),

    ('junaid@pettis.test', 'Coco', 'BREATHING_OR_COLLAPSE', 'CRITICAL', 'RESOLVED',
     'Coco was breathing with her mouth open and tail bobbing after the kitchen filled with smoke.',
     'House 12, Road 5, Dhanmondi, Dhaka', NULL, NULL, 'Kitchen window side',
     'Moved to fresh air; vet checked her and she is fine now.', 72),

    ('junaid@pettis.test', 'Bruno', 'RESCUE_OR_TRANSPORT', 'MEDIUM', 'CANCELLED',
     'Bruno slipped his lead near the lake and is stuck behind the fence.',
     'Dhanmondi Lake, Road 8 side, Dhaka', 23.74480, 90.37800, 'Near the Rabindra Sarobar stage',
     'He found his own way back out. No help needed.', 240)
)
INSERT INTO sos_requests (owner_id, pet_id, pet_name, species, breed, age_years, assistance_type, urgency,
                          description, incident_address, latitude, longitude, landmark, contact_phone,
                          contact_name, status, responder_note, created_at, updated_at, resolved_at)
SELECT u.id, p.id, p.name, p.species, p.breed, p.age_years, s.assistance_type, s.urgency,
       s.description, s.incident_address, s.latitude, s.longitude, s.landmark, p.owner_phone,
       u.full_name, s.status, s.responder_note,
       now() - make_interval(hours => s.age_hours),
       now() - make_interval(hours => s.age_hours),
       CASE WHEN s.status = 'RESOLVED' THEN now() - make_interval(hours => s.age_hours - 2) END
FROM seed s
JOIN users u ON u.email = s.owner_email
JOIN pets p ON p.owner_id = u.id AND p.name = s.pet_name
WHERE NOT EXISTS (
    SELECT 1 FROM sos_requests r
    WHERE r.pet_id = p.id AND r.description = s.description
);
-- psql prints "INSERT 0 4" the first time and "INSERT 0 0" on a second run.

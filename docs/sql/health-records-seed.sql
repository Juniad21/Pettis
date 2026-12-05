-- Pettis Stage 3: Digital Pet Health Records - demo data (PostgreSQL)
--
-- Adds 10 realistic records to the demo pets of junaid@pettis.test (created by seed-demo-data.ps1):
--   Bruno (dog), Mishti (cat), Coco (bird).
--   3 allergies (MILD, MODERATE, SEVERE), 2 treatments, 3 vet visits (two with follow-ups: one past,
--   one future), 2 medical history entries.
--
-- * No hardcoded ids: pets are found by the owner's email and the pet name.
-- * Safe to run twice: a row is skipped when the same pet already has a record with the same
--   title and record date.
-- * If the user or a pet does not exist, its rows are simply not inserted (no error).
-- * Needs the health_records table: start the backend once (Hibernate creates it) or run
--   health-records-schema.sql first.
-- * Dates are fixed so the script stays idempotent. The future follow-up is 2027-03-15.
--
--   psql:  \c pettis
--          \i 'D:/pettis/docs/sql/health-records-seed.sql'

WITH seed (owner_email, pet_name, type, title, record_date, severity, vet_name, clinic_name,
           diagnosis, treatment, medication, follow_up_date, details) AS (
    VALUES
    -- ---------- Allergies ----------
    ('junaid@pettis.test', 'Bruno', 'ALLERGY', 'Chicken protein allergy', DATE '2025-11-10', 'MODERATE',
     NULL, NULL, NULL, NULL, NULL, NULL::date,
     'Itchy skin, paw licking and repeated ear infections after chicken-based food. Switched to a lamb and rice diet; symptoms cleared in about 6 weeks.'),

    ('junaid@pettis.test', 'Bruno', 'ALLERGY', 'Flea bite dermatitis', DATE '2026-06-14', 'MILD',
     NULL, NULL, NULL, NULL, NULL, NULL::date,
     'Red bumps near the base of the tail in summer. Monthly flea prevention keeps it under control.'),

    ('junaid@pettis.test', 'Mishti', 'ALLERGY', 'Penicillin (amoxicillin)', DATE '2026-02-20', 'SEVERE',
     NULL, NULL, NULL, NULL, NULL, NULL::date,
     'Facial swelling and vomiting within an hour of amoxicillin. Never give penicillin-type antibiotics; tell every vet.'),

    -- ---------- Treatments ----------
    ('junaid@pettis.test', 'Bruno', 'TREATMENT', 'Ear infection treatment', DATE '2025-11-18', NULL,
     'Dr. Farhana Akter', NULL, NULL,
     'Ear cleaning at the clinic, then drops at home',
     'Otomax ear drops, 5 drops in each ear twice a day for 10 days',
     DATE '2025-12-02',
     'Linked to the chicken allergy flare-up. Both ears clear at the follow-up.'),

    ('junaid@pettis.test', 'Mishti', 'TREATMENT', 'Deworming course', DATE '2026-08-05', NULL,
     'Dr. Tanvir Hasan', NULL, NULL,
     'Oral dewormer',
     'Drontal Cat, 1 tablet; repeat after 3 months',
     DATE '2026-11-05',
     'Routine deworming. Weight 3.8 kg on the day.'),

    -- ---------- Vet visits ----------
    ('junaid@pettis.test', 'Bruno', 'VET_VISIT', 'Annual health check-up', DATE '2026-09-15', NULL,
     'Dr. Farhana Akter', 'Dhaka Pet Care Clinic',
     'Healthy; about 2 kg overweight; early tartar on the back teeth',
     'Reduce food by 10% and add a daily 30-minute walk',
     NULL,
     DATE '2027-03-15',
     'Weight 34 kg. Heart, lungs and joints normal. Re-check weight and teeth in six months.'),

    ('junaid@pettis.test', 'Mishti', 'VET_VISIT', 'Eye discharge check', DATE '2026-11-20', NULL,
     'Dr. Tanvir Hasan', 'Gulshan Animal Hospital',
     'Mild conjunctivitis (left eye)',
     'Clean the eye with saline twice a day',
     'Tobramycin eye drops, 1 drop three times a day for 7 days',
     DATE '2026-11-27',
     'No antibiotics from the penicillin family because of her allergy.'),

    ('junaid@pettis.test', 'Coco', 'VET_VISIT', 'Beak and nail trim', DATE '2026-10-08', NULL,
     'Dr. Tanvir Hasan', 'Gulshan Animal Hospital',
     'Healthy weight, feathers in good condition',
     'Beak and nail trim',
     NULL,
     NULL::date,
     'Next trim in about 3 months, or sooner if the nails catch on the cage.'),

    -- ---------- Medical history ----------
    ('junaid@pettis.test', 'Bruno', 'MEDICAL_HISTORY', 'Hip dysplasia screening', DATE '2025-06-02', NULL,
     'Dr. Farhana Akter', 'Dhaka Pet Care Clinic',
     'Mild hip dysplasia, left side',
     NULL, NULL, NULL::date,
     'X-ray at 2.5 years. No treatment needed yet; keep his weight down and avoid long stair climbs.'),

    ('junaid@pettis.test', 'Mishti', 'MEDICAL_HISTORY', 'Spayed', DATE '2025-03-12', NULL,
     'Dr. Tanvir Hasan', 'Gulshan Animal Hospital',
     NULL, NULL, NULL, NULL::date,
     'Routine spay surgery. Stitches removed after 10 days; recovered well.')
)
INSERT INTO health_records (pet_id, type, title, record_date, details, severity, vet_name, clinic_name,
                            diagnosis, treatment, medication, follow_up_date, attachment_url,
                            created_at, updated_at)
SELECT p.id, s.type, s.title, s.record_date, s.details, s.severity, s.vet_name, s.clinic_name,
       s.diagnosis, s.treatment, s.medication, s.follow_up_date, NULL,
       now(), now()
FROM seed s
JOIN users u ON u.email = s.owner_email
JOIN pets p ON p.owner_id = u.id AND p.name = s.pet_name
WHERE NOT EXISTS (
    SELECT 1 FROM health_records h
    WHERE h.pet_id = p.id AND h.title = s.title AND h.record_date = s.record_date
);
-- psql prints "INSERT 0 10" the first time and "INSERT 0 0" on a second run.

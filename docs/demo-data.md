# Demo data

Pettis can fill an empty database with rows for every feature. Most of it is off by default.

## Turn it on

1. Set `APP_SEED_ENABLED` to `true` in your backend settings.
2. Set `SEED_DEMO_PASSWORD` (8 characters or more). New demo accounts get this password.
3. Start the backend. A table in the log shows what was added.

Starting again is safe: only missing rows are added, and nothing is changed or deleted.

The demo vets, consultations and adoption listings have their own switch, `APP_CARE_DEMO_ENABLED`. It is on unless you set
it to `false`. Turn it off on a public site, because its accounts share one known password.

## Who is in it

| Accounts | Where they come from |
|----------|----------------------|
| Pet owners (`*.owner@pettis.example`) | Fictional, always added |
| Providers, volunteers and vets (`@pettis.example`) | Fictional, always added |
| Your own test accounts | Optional, from the untracked file `backend/seed/demo-users.local.json` |

Pettis never sends email to `@pettis.example` addresses.

## Where the code is

Everything is in `com.pettis.demo`. `DemoDataSeeder` runs first. `DemoActivitySeeder` runs next and calls
`DemoCareSteps`, `DemoSocialSteps` and `DemoServiceSteps`. `CareDemoSeeder` adds the vets and adoption listings.

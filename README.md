# Arabety

Arabety is a native Android marketplace connecting car owners with verified automotive workshops and technicians. The repository contains the Jetpack Compose client and the complete Supabase backend contract.

## Implemented MVP

- Guest workshop discovery with exact, all-selected specialty matching
- PostGIS radius search and map/list results
- Egyptian phone OTP through Supabase Auth and Twilio Verify
- Atomic, instant appointment booking with recurring availability and date exceptions
- Owner and workshop appointment actions, Realtime Broadcast support, and FCM push delivery
- Reviews restricted to completed appointments, one editable review per appointment
- Workshop onboarding, specialty submission, weekly scheduling, and in-app admin approval
- RLS, immutable admin authorization, audit logging, and role-aware data access

## Local setup

1. Install Android Studio with Android SDK 35, JDK 17+, Docker, and the Supabase CLI.
2. Copy `local.properties.example` to `local.properties` and set the Android SDK, Supabase URL/key, and Google Maps key.
3. Add the Firebase Android app file at `app/google-services.json`. The build remains usable without it, but push delivery will be disabled.
4. Start and validate the backend:

   ```bash
   supabase start
   supabase db reset
   psql "$LOCAL_DATABASE_URL" -f supabase/tests/database_contract.sql
   psql "$LOCAL_DATABASE_URL" -f supabase/tests/exact_search.sql
   ```

5. Run the Android checks and app:

   ```bash
   ./gradlew test
   ./gradlew assembleDebug
   ```

6. Against an isolated staging project, run the peak discovery profile with k6:

   ```bash
   SUPABASE_URL=https://staging-project.supabase.co \
   SUPABASE_PUBLISHABLE_KEY=sb_publishable_staging k6 run tests/load/search.js
   ```

No service-role, Twilio, Firebase service-account, or webhook secret belongs in the Android project.

## Hosted Supabase configuration

- Enable Phone Auth and configure Twilio Verify. Set OTP/CAPTCHA rate limits before production.
- Enable PostGIS in the `extensions` schema, then apply all migrations with `supabase db push`.
- Add an immutable admin claim to selected users' `raw_app_meta_data`, for example `{"is_admin": true}`. Users must refresh their session after a claim change.
- Deploy `admin-workshop` and `appointment-notification` Edge Functions.
- Add `FIREBASE_SERVICE_ACCOUNT_JSON` and `APPOINTMENT_WEBHOOK_SECRET` as Edge Function secrets.
- Configure a Database Webhook for appointment inserts/updates targeting `appointment-notification`, with the matching `x-webhook-secret` header.
- Configure Realtime private channels and verify the `realtime.messages` authorization policy from the migration.
- Supply Google Maps and Firebase configuration separately for development, staging, and production.

## Backend invariants

- Only approved workshops appear in discovery.
- Search specialties use immutable UUIDs and equality; selecting several requires every one to be verified.
- `book_appointment` takes a transaction-level advisory lock and rechecks availability/capacity before inserting.
- Workshop publication and specialty verification are admin-only RPC operations.
- Clients cannot write appointment state directly; cancellation and service outcome go through guarded RPCs.
- All timestamps are stored in UTC; recurring workshop hours use `Africa/Cairo` by default.

## Current release boundary

Payments, chat, workshop galleries, vehicle garages, parts commerce, towing, automatic reminders, independent technician discovery, Arabic translations, and a separate web admin console are intentionally deferred.

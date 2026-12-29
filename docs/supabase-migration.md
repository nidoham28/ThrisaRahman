# Supabase migration

## Android configuration

Set these values in `local.properties` (recommended), as Gradle properties, or as environment variables. Do not commit `local.properties` or a service-role key:

```properties
SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_OR_PUBLISHABLE_KEY
```

Use the publishable/anon key only. Do not put a `service_role` key in the app.

## Supabase setup

1. Create or select a Supabase project.
2. Run `docs/supabase-schema.sql`, `docs/conversation.sql`, then `docs/chat_history.sql` in the Supabase SQL editor.
3. Enable Email auth in Supabase Authentication providers.
4. Configure the email confirmation and password recovery redirect URLs.
5. Add `naira://auth-callback` to the Supabase project's allowed redirect URLs. The app handles email confirmation and password recovery links through this callback.
6. Add the Android app configuration values to `local.properties`, Gradle properties, or the matching environment variables, then sync Gradle.

`conversations` stores one row per user/session ID. `chat_history` stores one message per row; multiple messages share the same `conversation_id`, and `message_id` identifies each message. New signed-in chat turns are mirrored to Supabase and deleting a Recent chat deletes its cloud conversation and messages. Existing local history is not uploaded automatically.

Settings are stored locally in SQLite (`naira_settings.db`). Supabase does not receive settings changes automatically; `settings_backups` stores one JSON snapshot per user, written only through Settings → Backup & Restore → Back up settings and applied on-device only through Restore settings.

## Data migration

The app uses Supabase Auth and Postgres at runtime. Existing Firebase Realtime Database data requires an explicit export/import:

- Export Firebase Authentication users and import them with generated password-reset or temporary-password handling.
- Export Realtime Database nodes `users`, `assistants`, `user_settings`, `reminders`, and `users/{uid}/providerKeys`.
- Insert them into the corresponding Supabase tables using the IDs and field names in `docs/supabase-schema.sql`.
- Provider API keys are sensitive: migrate them in a secure, authorized server-side process and never log/export plaintext.

After migration, rotate provider keys if they may have been exposed. Keep the Supabase URL and publishable/anon key configured for the app.

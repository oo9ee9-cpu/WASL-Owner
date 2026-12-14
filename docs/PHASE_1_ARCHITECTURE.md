# WASL Owner — Phase 1 Architecture

## Project boundary
- Android application ID / namespace: `com.wasl.owner`.
- Separate repository: `oo9ee9-cpu/WASL-Owner`.
- Shared Supabase project: `wvkyalwjjepquhvxfdka`.
- Authentication uses the same Supabase Auth tenant as WASL.
- Android contains only the publishable key. The service-role key remains in Edge Function secrets.

## Repository layout
```
WASL-Owner/
├── .github/workflows/android.yml
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/com/wasl/owner/
│           ├── MainActivity.kt
│           └── core/
│               ├── config/SupabaseConfig.kt
│               └── security/OwnerGuard.kt
├── docs/PHASE_1_ARCHITECTURE.md
└── supabase/migrations/
    └── 202612140002_owner_private_schema_hardening.sql
```

## Server-side Owner Guard
1. Sign in through the existing Supabase Auth endpoint.
2. Call `wasl-owner-dashboard` with the access token.
3. Edge Function validates the JWT using Supabase Auth `getUser(token)`.
4. It checks `private.wasl_owner_admins.user_id` and requires `role = 'owner'`.
5. Normal users receive HTTP 403; invalid sessions receive HTTP 401.
6. Every privileged Edge Function must repeat this server-side authorization check.

A UID or role stored in Android preferences is never proof of ownership. Never ship the service-role key in the APK.

## Existing WASL tables and verified fields
- `auth.users`: id, email, phone, created_at.
- `public.profiles`: id, username, full_name, avatar_url, bio, public_id, is_verified, is_deactivated, created_at.
- `public.user_devices`: user_id, device_name, platform, last_seen_at, created_at.
- `public.conversations`.
- `public.chat_messages`: conversation_id, sender_id, message_type, body, created_at.
- `public.messages`: sender_id, recipient_id, content, read_at, created_at.
- `public.posts`: user_id, content, media_urls, visibility, created_at.
- `public.post_reports`: post_id, reporter_id, reason, details, created_at, status, reviewed_by, reviewed_at, resolution_note.
- `public.wasl_channels`; `public.wasl_communities`.

## Private administration tables
- `private.wasl_owner_admins`: user_id, role, created_at, created_by.
- `private.wasl_user_controls`: user_id, ban_until, ban_reason, is_permanently_banned, is_muted, mute_until, mute_reason, updated_at, updated_by.
- `private.wasl_banned_words`: id, word, is_active, created_at, created_by.
- `private.wasl_moderation_audit`: id, actor_id, action, target_user_id, target_content_id, details, created_at.

## Security boundary
The private schema is not a client API. Revoke schema/table privileges from anon and authenticated. Edge Functions use service_role only after validating JWT and owner row. RLS stays enabled as defense in depth. No client-writable owner-role policy is permitted.

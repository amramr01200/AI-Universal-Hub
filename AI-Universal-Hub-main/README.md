# AI Universal Hub 0.3.0

Android-first AI workspace using Kotlin, Jetpack Compose and AndroidX. Arabic is the default language with an English toggle. The project includes chat/provider configuration, encrypted provider credentials, model discovery for OpenAI-compatible endpoints, Termux/MCP/GitHub tooling, local knowledge storage, Master Brain planning and a live multi-provider Brain Fusion adapter.

## Build
- JDK 17
- Android SDK 35 + Build Tools 35.0.0
- Gradle 8.9

From the repository root:

```bash
gradle --no-daemon assembleDebug
```

Or run the GitHub Actions workflow **Build Android APK**. It uploads `app-debug.apk` as an artifact. A production release should use a signing keystore stored only in GitHub Actions secrets; never commit signing keys or provider credentials.

## Provider setup
1. Open the app's AI settings from the chat screen.
2. Add a provider using its OpenAI-compatible API base URL and API key if required.
3. Fetch models from the provider and select a model.
4. Open the Brain tab and use Brain Fusion to query the saved providers with selected models.

The FreeModel endpoint from the product specification is pre-listed as `https://freemodel.in/v1`. Check the provider's current API-key and model availability requirements at the provider itself.

## Security and platform limits
- Provider keys are stored with AndroidX encrypted preferences backed by Android Keystore.
- Secrets must never be committed, logged, placed in prompts, or synced to unrelated services.
- GitHub repository analysis is read-only; downloaded source is not executed.
- Termux commands require Termux, its compatible RUN_COMMAND service, and user-granted permission. Android apps cannot acquire unrestricted control of other apps, VPNs, or system files.
- External account integrations require OAuth/API setup and explicit user authorization. Cloud storage providers have independent quotas; no unlimited free storage is promised.

## Canonical requirements and honest implementation status
See `PRODUCT_SPECIFICATION.md` for the complete product brief and `IMPLEMENTATION_STATUS_AR.md` for implemented features, external blockers, and the exact verification limits of this build. A connector contract or catalog entry is not proof that an account integration is live.

## Supabase
The optional schema is in `supabase/schema.sql`. Review it in your own Supabase project, configure Auth and RLS, and do not place service-role keys in the Android app. Client apps must use user-scoped Auth tokens and publishable/anon credentials only.

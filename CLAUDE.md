# DadPlayer

Android app with two simultaneous players: one always on the speaker and the other always on Bluetooth headphones. It plays local music and podcasts.

Read before changing something:

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): how it works, and the Android behavior behind each decision. Update it when a change makes it outdated.
- [CONTRIBUTING.md](CONTRIBUTING.md): commands and code style.
- [docs/TESTING.md](docs/TESTING.md): how to check playback, podcasts and animations on the emulator.

## Rules

- Never say something works without checking it. If it can only be checked by ear or on a real phone, say so.
- After changing `playback`, go through the list in `docs/TESTING.md`. Unit tests only simulate the phone, so they don't prove where Android plays each sound.
- New code comes with tests, except views. `./gradlew koverVerifyDebug` checks it.
- No comments inside functions. KDoc only for reasons the code can't express.
- Prefer simple, maintainable code to workarounds that hide small visual flaws. If a flaw needs one, ask first.
- Screens only use `ui/design`. One movement per touch, and no bounces.
- User-facing text goes in `values` and `values-es`. The rest of the project is in English.
- Changes to Room entities need a migration, because the databases hold the user's data.
- Check library versions at the source instead of relying on memory.

## Out of scope

- A YouTube player inside the app, or playing only the audio of its videos.
- Music streaming, accounts, ads and analytics.
- Background jobs, such as new episode notifications.

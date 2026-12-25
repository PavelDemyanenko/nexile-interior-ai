# Contributing

Thanks for your interest in Interior AI!

## Development setup

Backend (Java 25, Maven):

```bash
cd backend
docker compose up -d            # PostgreSQL+pgvector, Redis, MinIO, API, worker (mock LLM)
mvn test                        # unit tests
mvn verify -Pquality            # + integration tests (Testcontainers) and PMD/Checkstyle/SpotBugs
```

Mobile (Kotlin Multiplatform, JDK 21+, Android SDK):

```bash
cd mobile
./gradlew :shared:testDebugUnitTest
./gradlew :androidApp:assembleDebug
```

## Code style

The build enforces PMD, Checkstyle and SpotBugs under the `quality` profile (`mvn verify -Pquality`).
Keep methods small, prefer the existing module layout (`shared` → `domain` → `infrastructure` →
`application`/`billing` → `api`), and add tests next to the code you change.

## Pull requests

- One focused change per PR, with a clear description of the *why*.
- Make sure `mvn verify -Pquality` (backend) and the Gradle tests (mobile) pass.
- Do not commit secrets, real catalog data, or generated images — the repo ships synthetic demo data only.

## License

By contributing you agree that your contributions are licensed under the project's
[AGPL-3.0](LICENSE) (see the license for what that means for networked use).

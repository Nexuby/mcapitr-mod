# Release

## Checklist

1. Update `mod_version` in `gradle.properties` and move the `unreleased` entry in `CHANGELOG.md` to the new
   version with today's date.
2. Run `./gradlew build` locally (JDK 25). All tests must pass.
3. Try every JAR (`fabric/versions/<minecraft>/build/libs/`) in a normal install of its Minecraft version +
   Fabric Loader + Fabric API, at least: open the browser, a server page, a chart, diagnostics, compare, settings,
   and joining a server you are allowed to join.
4. Commit, then tag: `git tag v<version>` and push the tag.
5. The `Release` workflow (`.github/workflows/release.yml`) builds, runs the tests, writes `SHA256SUMS.txt` and
   creates a **draft** GitHub release with all JARs. Check the files and publish the draft by hand.

## Modrinth and CurseForge

Nothing is uploaded automatically. Publishing to Modrinth or CurseForge is done by the project owner, by hand,
with the texts in [`PROJECT_DESCRIPTION.md`](PROJECT_DESCRIPTION.md). If uploads are automated later, the tokens
go into GitHub environment secrets (for example an environment named `release` with required reviewers), never
into the repository, and the upload step must only run for a published tag.

Name on both sites: **Live Server Browser - MCAPI.TR**. Environment: client only. Loader: Fabric. Dependencies:
Fabric API (required).

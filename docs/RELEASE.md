# Release

## Checklist

1. Update `mod_version` in `gradle.properties` and move the `unreleased` entry in `CHANGELOG.md` to the new
   version with today's date.
2. Run `./gradlew build` locally (JDK 25). All tests must pass. The last CI run on `main` must be green, including
   the `patch-versions` jobs, which compile each JAR against the other Minecraft versions in its range.
3. Try every JAR (`fabric/versions/<minecraft>/build/libs/`) in a normal install of its Minecraft version +
   Fabric Loader + Fabric API, at least: open the browser, a server page, a chart, diagnostics, compare, settings,
   and joining a server you are allowed to join. There are six:

   | JAR | Minecraft | Java |
   |---|---|---|
   | `+1.21.6` | 1.21.6–1.21.8 | 21 |
   | `+1.21.9` | 1.21.9–1.21.10 | 21 |
   | `+1.21.11` | 1.21.11 | 21 |
   | `+26.1` | 26.1–26.1.2 | 25 |
   | `+26.2` | 26.2 | 25 |
   | `+26.3` | 26.3 | 25 |

   Each JAR is built against the first version of its range; the later ones are only compiled in CI, so try one
   of them too when there is time.
4. Commit, then tag: `git tag v<version>` and push the tag.
5. The `Release` workflow (`.github/workflows/release.yml`) builds, runs the tests, checks that there is one JAR
   per `fabric/versions/` folder, writes `SHA256SUMS.txt` and creates a **draft** GitHub release with all JARs.
   Started by hand (`workflow_dispatch`) it only uploads the files as a workflow artifact, without a release. Check the files and publish the draft by hand.

## Modrinth and CurseForge

Nothing is uploaded automatically. Publishing to Modrinth or CurseForge is done by the project owner, by hand,
with the texts in [`PROJECT_DESCRIPTION.md`](PROJECT_DESCRIPTION.md). If uploads are automated later, the tokens
go into GitHub environment secrets (for example an environment named `release` with required reviewers), never
into the repository, and the upload step must only run for a published tag.

Name on both sites: **Live Server Browser - MCAPI.TR**. Environment: client only. Loader: Fabric. Dependencies:
Fabric API (required).

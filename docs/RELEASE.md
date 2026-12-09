# Release

## Checklist

1. Update `mod_version` in `gradle.properties` and move the `unreleased` entry in `CHANGELOG.md` to the new
   version with today's date.
2. Run `./gradlew build` locally (JDK 25). All tests must pass. The last CI run on `main` must be green, including
   the `patch-versions` jobs, which compile each JAR against the other Minecraft versions in its range.
3. Try every JAR (`mod/versions/<minecraft>-<loader>/build/libs/`) in a normal install of its Minecraft version and
   loader (Fabric Loader + Fabric API, NeoForge, or Forge), at least: open the browser, a server page, a chart,
   diagnostics, compare, settings, and joining a server you are allowed to join. There are 18: the six ranges below,
   each for Fabric, NeoForge and Forge.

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
   per `mod/versions/` folder, writes `SHA256SUMS.txt` and creates a **draft** GitHub release with all JARs.
   Started by hand (`workflow_dispatch`) it makes no GitHub release; it uploads the files as a workflow artifact and,
   with *dry_run* ticked (the default), only checks the Modrinth and CurseForge setup. Check the files and publish
   the draft by hand.

## Modrinth and CurseForge

The `publish` job of the `Release` workflow uploads every JAR to both sites with `scripts/publish.py` (Python
standard library only, no third-party action sees the tokens). Each JAR becomes one version: on Modrinth
`<version>+<minecraft>-<loader>` (for example `1.1.0+1.21.6-neoforge`; 1.0.0 was Fabric only and used
`1.0.0+1.21.6`), on CurseForge one file, both named "Live Server Browser <version> for Minecraft <range> (<Loader>)",
with the loader and the client side; Fabric builds also get Fabric API as a required dependency. The Minecraft
versions come from `publish_game_versions` in `mod/versions/<minecraft>-<loader>/gradle.properties`;
add a version there when a JAR starts supporting it. The changelog is the `CHANGELOG.md` section of the version.

1.0.0 (2026-12-09) was uploaded by hand on both sites and its GitHub release was made by hand from the same local
JARs. 1.1.0 (2026-12-09) was done the same way, but only its 12 NeoForge and Forge files went to Modrinth and
CurseForge; Fabric stays at 1.0.0 there (1.1.0 changes only the file name and the User-Agent for Fabric). The GitHub
release has all 18 JARs. Modrinth refuses version names over 64 characters, so `publish.py` writes "MC" instead of
"Minecraft" when a name is longer (only 1.21.9–1.21.10 NeoForge so far). Modrinth project `live-server-browser`, CurseForge project id `1862427`. Without `MODRINTH_PROJECT_ID` and
`CURSEFORGE_PROJECT_ID` the `publish` job uploads nothing, and the draft step leaves an existing release alone.

### One-time setup (project owner)

1. Create the projects by hand (the sites need a project before files can be uploaded):
   - **Modrinth**: name, summary and categories from [`PROJECT_DESCRIPTION.md`](PROJECT_DESCRIPTION.md), body from
     [`../media/DESCRIPTION.md`](../media/DESCRIPTION.md), icon `media/brand/icon.png`, gallery `media/gallery/*.png`.
     Client side: required, server side: unsupported. License MIT, source link the GitHub repository.
   - **CurseForge** (Minecraft > Mods): the same texts and icon. CurseForge reviews new projects before they are
     public.
2. GitHub repository > Settings > Environments > **New environment** named `release`. Add yourself under
   *Required reviewers*, so every upload waits until you approve it.
3. In that environment add two **secrets** (never put them in the repository or in a chat):
   - `MODRINTH_TOKEN`: Modrinth > Settings > Personal access tokens, scopes *Read projects*, *Read versions* and
     *Create versions*.
   - `CURSEFORGE_TOKEN`: CurseForge > account > API tokens (the upload token, not the Core API key).
4. Add two **variables** (Settings > Secrets and variables > Actions > Variables): `MODRINTH_PROJECT_ID` (the
   project id or slug) and `CURSEFORGE_PROJECT_ID` (the number in the project's About box). A site whose variable
   is empty is skipped.
5. Check the setup without uploading: Actions > Release > *Run workflow* with *dry_run* ticked. The log lists the
   project, the token check and every file with its game versions; a Minecraft version a site does not know fails
   the run.

### Each release

After step 4 of the checklist the tag push builds, drafts the GitHub release and starts `publish`, which waits
for your approval in the `release` environment. Then publish the GitHub draft by hand.

If an upload fails half way: Modrinth versions that already exist are skipped, so run the workflow again from the
tag (*Run workflow* > *Use workflow from* > the tag, *dry_run* unticked). CurseForge has no such check; if some
CurseForge files went up, run it again with *platforms* = `modrinth` and upload the missing CurseForge files by
hand.

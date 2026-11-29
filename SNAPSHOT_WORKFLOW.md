# JDMX Snapshot Deployment & Upload Workflow

This guide instructs developer agents on how to build, test, deploy, and push snapshot updates for JDMX.

---

## 1. Prerequisites (Already Configured)
- **Maven Distribution**: Configured in `pom.xml` (`maven-root1-de-snapshots` pointing to `https://maven.root1.de/snapshots`).
- **Authentication**: Credentials are configured in `~/.m2/settings.xml` under server ID `maven-root1-de-snapshots`.
- **Attached Artifacts**: `pom.xml` automatically attaches `CHANGELOG.md` (`classifier: changelog`, `type: md`) and sources (`-sources.jar`).
- **Current Version**: Must always remain on `-SNAPSHOT` during active development (e.g. `0.39.0-SNAPSHOT`).

---

## 2. Mandatory Upload & Push Workflow

Whenever you complete a feature, bugfix, or code change, execute the following steps in order:

### Step 1: Run Unit Tests
Before deploying or committing, all tests must pass:
```bash
mvn clean test
```
*Requirement: 100% green tests (zero failures, zero errors).*

### Step 2: Deploy Snapshot to Maven Repository
Deploy the Fat-JAR (`-all.jar`), sources, `changelog.md`, and updated `maven-metadata.xml` to `maven.root1.de`:
```bash
mvn deploy -DskipTests
```
*Note: This automatically uploads the build to `https://maven.root1.de/snapshots/de/exit/jdmx/` and updates the timestamp.*

### Step 3: Commit and Push to GitHub
Commit all code changes with a concise English commit message (e.g., `feat: ...`, `fix: ...`):
```bash
git add .
git commit -m "feat: <description of changes>"
git push origin main
```

---

## 3. Critical Rules for Developer Agents
1. **Never Cut SemVer Releases on Your Own**:
   Do not change the version to a release or create GitHub releases for intermediate steps. Releases are created only upon explicit user request or milestone completion.
2. **Always Keep the SNAPSHOT Suffix**:
   The version in `pom.xml` must always end with `-SNAPSHOT` (e.g. `0.39.0-SNAPSHOT`).
3. **Timestamp Integrity**:
   Do not modify `<maven.build.timestamp.format>yyyy-MM-dd'T'HH:mm:ss'Z'</maven.build.timestamp.format>` in `pom.xml`, as the in-app updater depends on accurate build timestamps.

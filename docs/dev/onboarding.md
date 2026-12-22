# Developer Onboarding

Welcome to the **jdmx** developer guide. Follow these steps to build, test, and run jdmx locally in a few minutes.

---

## 1. Prerequisites

- **Java Development Kit (JDK) 21 LTS** (Eclipse Adoptium Temurin 21 recommended)
- **Apache Maven 3.9+**
- **IDE:** IntelliJ IDEA (recommended) or VS Code with *Extension Pack for Java*

Verify your environment:

```bash
java -version
javac -version
mvn -version
```

---

## 2. Run in 60 Seconds

### IntelliJ IDEA

1. Choose **File → Open...** and select the `jdmx` directory containing `pom.xml`.
2. Let Maven import dependencies automatically.
3. Run `src/main/java/de/exit/jdmx/JdmxApplication.java`.

### Terminal

```bash
mvn clean compile exec:java
```

---

## 3. Essential Maven Commands

| Command | Purpose |
| :--- | :--- |
| `mvn test` | Runs the JUnit 5 test suite (539+ automated tests). |
| `mvn test -Dtest=TimelineServiceTest` | Runs a single test class for fast iteration. |
| `mvn package -DskipTests` | Builds the executable fat JAR under `target/jdmx-<version>-all.jar`. |
| `mvn javadoc:javadoc` | Generates API docs under `target/reports/apidocs/index.html`. |
| `mvn clean` | Removes the `target/` build directory. |

---

## 4. Three Core Architecture Rules

### Rule 1: Strict MVC Separation

- **Core & Service (`de.exit.jdmx.core` / `de.exit.jdmx.service`):** All DMX math, fader curves, fade times, HTP/LTP merging, audio streams, and hardware drivers live here.
- **JavaFX View (`de.exit.jdmx.ui`):** Pure view and event dispatcher. Never put DMX calculations, audio decoding, or networking code inside UI classes.

### Rule 2: Thread Safety & `Platform.runLater`

- **JavaFX Application Thread:** Renders UI and handles user input.
- **DMX Engine Thread:** Sends 40 Hz DMX frames continuously.
- **Audio Playback Threads:** Decode MP3/WAV streams per track.

Always wrap UI updates triggered from background threads in `Platform.runLater(() -> { ... })`.

### Rule 3: Test-Driven Development (TDD)

1. Write a failing JUnit 5 test in `src/test/java/...` first (**Red**).
2. Implement the minimal code in core/service until tests pass (**Green**).
3. Refactor cleanly and keep `mvn test` 100% green before committing.

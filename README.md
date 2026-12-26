# sb · Spring Starter CLI

Create Spring Boot projects and manage Maven dependencies from the terminal. `sb` uses Spring Initializr to generate applications and edits your local `pom.xml` when you add or remove dependencies. Independent project, licensed under MIT.

```sh
sb init order-api --deps web
cd order-api
sb i actuator
sb run
```

## Install in one command

Install a full **JDK 17 or newer** first. Check `java -version` and `javac -version`. If multiple JDKs are installed, set JAVA_HOME to the one you want. No administrator permissions or global Maven installation are needed for generated projects.

### Windows · PowerShell

```powershell
irm https://github.com/MunafBadarpura/spring-starter-cli/releases/latest/download/get.ps1 | iex
```

Run `sb --version`. The installer adds `%LOCALAPPDATA%\SpringStarter\bin` to your user PATH. Restart other terminals to pick up changes. If another command uses the name sb, use `sb.cmd`.

### macOS and Linux · Bash or Zsh

Requires curl, unzip and either shasum or sha256sum.

```sh
curl -fsSL https://github.com/MunafBadarpura/spring-starter-cli/releases/latest/download/get.sh | sh && export PATH="$HOME/.sb/bin:$PATH"
```

Run `sb --version`. The installer uses `~/.sb/bin` and updates your shell profile. For other shells, add that directory to PATH manually.

**Updates** — rerun the install command. To pin a release replace `latest/download` with `download/v0.1.1`. The commands execute a script from GitHub. Review the [release assets](https://github.com/MunafBadarpura/spring-starter-cli/releases) first if you prefer. Each installer checks the archive against its embedded SHA-256 before extraction. To install manually, extract the release ZIP and run `.\install.ps1` or `sh install.sh` inside it. Use `sh install.sh --no-profile` to manage PATH yourself.

## Your first API

Open a terminal in your projects directory.

```sh
sb init order-api --group com.example --deps web
cd order-api
sb i actuator
sb test
sb run
```

Visit http://localhost:8080/actuator/health and look for UP. Stop with Ctrl+C. A 404 at the root URL is normal until you add a controller.

## Work with an existing project

From the directory containing your Maven POM, preview a change and check the resulting build.

```sh
sb doctor
sb aliases redis
sb i redis postgres --dry-run
sb i redis postgres
sb list
sb verify
```

If the app now requires a database, configure its connection or use `sb undo` to revert the last edit. For a library outside the alias catalog, use `sb search jjwt`, review the results and pass the full coordinate with its version. For example, `sb i org.apache.commons:commons-lang3@3.18.0` pins that exact version. Use `sb remove org.apache.commons:commons-lang3` to remove it.

## Uninstall

Windows PowerShell runs `& "$env:LOCALAPPDATA\SpringStarter\bin\uninstall.ps1" -Uninstall`. On macOS or Linux run `sh "$HOME/.sb/bin/uninstall.sh" --uninstall`. Restart your shell. Projects and POM backups are preserved.

Any platform can run java -jar /absolute/path/to/bin/sb.jar help. CLI minimum is JDK 17. Generated projects target Java 17 on JDK 17–20 and Java 21 on newer JDKs. Use --java to choose another version supported by Initializr. Maven is optional when a wrapper is present. Initializr, remote search and uncached Maven downloads require network access.

## Commands

| Command | Behavior |
| --- | --- |
| sb init | Prompt for project name, group, Java and comma-separated dependencies |
| sb init shop --group dev.example --java 21 --deps web,jpa,postgres | Request a Java Maven application from start.spring.io using the service's current default Boot version |
| sb init shop --boot VERSION | Select an available Boot release |
| sb aliases redis | Filter the local catalog for the current Boot major, defaulting to 4 outside projects |
| sb search jjwt | Show matching local Boot 4 aliases and query the Maven Central index |
| sb i redis kafka postgres --dry-run | Preview a batch without writing |
| sb i redis kafka postgres | Add direct managed dependencies and skip existing coordinates |
| sb i org.apache.commons:commons-lang3@3.18.0 | Pin a specific external artifact. Review versions before use |
| sb remove redis org.apache.commons:commons-lang3 | Remove matching direct declarations by alias or coordinates |
| sb list | Print direct dependencies and declared versions |
| sb undo | Swap the last saved POM with the current file if no other edits occurred |
| sb doctor | Parse the POM, show detected Boot and compare a literal java.version to the current runtime |
| sb test / sb build / sb verify | Run Maven test, package or verify |
| sb clean / sb run | Run Maven clean or spring-boot:run |

Use sb help for syntax. All project operations target the current directory. Exit status is zero on success. Maven failures propagate the Maven exit code. Use sb i in place of sb add or sb install and sb remove in place of sb rm or sb uninstall.

## Behavior and boundaries

- Project generation uses Initializr dependency IDs. Shortcuts include jpa, redis, pg, postgres, mongo, mongodb, elasticsearch, neo4j and amqp. Individual releases may offer different IDs. A project name must start with a letter. Existing destinations are refused.
- Local additions use a separate built-in catalog with 62 names including synonyms. Aliases require a Boot 3 or 4 starter parent or imported spring-boot-dependencies BOM. Boot 3.5 and 4 are the primary targets. Earlier minors can omit individual artifacts. No network request or Maven execution occurs during editing. Use sb verify to resolve dependencies and check compatibility.
- Explicit group:artifact@version works in ordinary Maven POMs. A pin overrides managed versions. Search results may be stale. Existing declarations are left intact. To change a version edit the existing declaration deliberately.
- This release edits direct dependency elements only. It leaves plugin sections, annotation processor paths, test companions, profiles, BOMs and application configuration alone. Removing dependencies can leave related entries in these areas. On JDK 23+ configure annotation processors explicitly when required. Adding a database driver does not set database credentials.
- Standard UTF-8 Maven 4.0.0 project model only, up to 4 MiB. No Gradle, parent-chain resolution, reactor-wide changes or automatic upgrades. Duplicate direct coordinates are refused. Use version control and avoid concurrent editing.
- One plaintext backup per absolute project path lives in ~/.sb/backups (Windows user profile .sb\backups). Protect these files like your POM. Use sb undo before further edits. Delete unneeded backups manually. Changes use a temporary file and atomic replacement on supported local filesystems.
- Run Maven commands only in trusted projects. They execute project wrapper scripts, plugins and tests. Review downloaded wrappers before running. Init sends project parameters to start.spring.io and search sends query text to search.maven.org. No telemetry.
- HTTP 400 usually indicates a dependency ID or release unavailable at Initializr. TLS errors on corporate networks require configuring trusted certificates for the JDK and Maven wrapper. No TLS verification bypass is included.

## Troubleshooting

- **Command missing** — reopen the terminal and run `Get-Command sb.cmd` on Windows or `command -v sb` on Unix. Check PATH and JAVA_HOME.
- **Unsupported Java version** — run `sb doctor` in the project. Select a matching JDK or generate a new project with `--java 17`.
- **Unknown dependency** — check `sb aliases` inside your project. Initializr IDs used by `init` can differ from local aliases.
- **Build fails** — review Maven's first error. Check network access and any required external services. Run `sb undo` to reverse the latest POM edit.

## Build and release from source

Run `build.cmd` on Windows or `sh build.sh` on Unix with a full JDK 17+. Run `pwsh -File ./package.ps1` to build the ZIP, checksum and version-specific installers under dist. Files named get.sh and get.ps1 at the repository root are templates.

CI checks the same archive on Windows, macOS and Ubuntu using JDK 17, 21 and 25. Manual runs and version tags also generate projects and run Maven verify. A matching v-prefixed version tag publishes the tested files with GitHub build provenance after all checks pass.

Report bugs via [GitHub Issues](https://github.com/MunafBadarpura/spring-starter-cli/issues). Include your OS, JDK, sb version and a minimal reproduction. Remove credentials and private repository details.

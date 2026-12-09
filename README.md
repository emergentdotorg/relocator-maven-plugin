# Relocator

Relocator is a Maven plugin that replaces specific dependencies with substitutes during the build. Conceptually, it
works like Maven's [dependency relocation](https://maven.apache.org/guides/mini/guide-relocation.html) mechanism, but
the replacements are driven entirely by plugin configuration — no specially prepared relocation POMs need to be
published to a repository.

Typical uses: swapping `log4j:log4j` for `ch.qos.reload4j:reload4j`, migrating off renamed artifacts, or forcing a fork
of a library in place of the original — including when the unwanted artifact only arrives *transitively* through
third-party dependencies.

## Usage

Declare the plugin with `<extensions>true</extensions>` and configure replacement rules. That's all: replacement happens
transparently on every build, before dependency resolution.

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.emergent.maven.plugins</groupId>
      <artifactId>relocator-maven-plugin</artifactId>
      <version>1.0</version>
      <extensions>true</extensions>
      <configuration>
        <replacements>
          <replacement>
            <from>log4j:log4j</from>
            <to>ch.qos.reload4j:reload4j:1.2.26</to>
          </replacement>
        </replacements>
      </configuration>
    </plugin>
  </plugins>
</build>
```

`<extensions>true</extensions>` is required — it is what allows the plugin to hook the build early enough (after project
models are read, before any resolution) to rewrite dependencies for the whole build, mojo executions, and all. Without
it only the diagnostic goals are available.

## Options

|      Element      | Default |                                                                                                                           Meaning                                                                                                                           |
|-------------------|---------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `<replaceDirect>` | `true`  | Whether the rules are applied to the dependencies declared in the project's own POM. Set it to `false` to leave declared dependencies exactly as written and replace only what arrives transitively. Transitive replacement is not affected by this option. |

## Replacement rules

Each `<replacement>` has two elements:

| Element  |                                       Format                                        |                                                                                                                                     Meaning                                                                                                                                     |
|----------|-------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `<from>` | `groupId:artifactId`, `groupId:artifactId:version`, or `groupId:artifactId:[range]` | What to match. GA match is exact. A plain version matches only that exact version; a [version range](https://maven.apache.org/enforcer/enforcer-rules/versionRanges.html) such as `[1.0,2.0)` matches versions inside the range. Without a version part, every version matches. |
| `<to>`   | `groupId:artifactId:version`                                                        | The full coordinates of the replacement. The version is required.                                                                                                                                                                                                               |

## How it works

At `afterProjectsRead` (before anything is resolved), for every project the plugin is configured on:

1. **Direct dependencies** declared in the POM that match a rule are rewritten in the in-memory model to the replacement
   coordinates. Scope, type, classifier, optionality, and exclusions are preserved. This pass is skipped when
   `<replaceDirect>false</replaceDirect>` is configured, leaving declared dependencies untouched.
2. **Transitive dependencies** are found by collecting the project's dependency graph (POM metadata only, no jar
   downloads). For each rule matched somewhere below a direct dependency, the plugin adds an `<exclusion>` for the
   matched artifact to every direct dependency that carries it and injects the replacement as a direct dependency, using
   the widest scope in which the matched artifact occurred. If the replacement is already a (possibly just-rewritten)
   direct dependency, only the exclusions are added.

Every applied replacement is logged at info level, prefixed with `relocator:`.

### Caveats

- Replacements affect **this build's** resolution and classpaths. The installed/deployed POM is the original file on
  disk, so consumers of a published artifact do not inherit the replacements — unlike true repository relocation, which
  acts at the consumer's resolution time.
- With `<replaceDirect>false</replaceDirect>`, a rule whose source is *both* declared directly and pulled in
  transitively still injects the target for the transitive occurrence, so the original and its replacement can end up on
  the classpath together.
- Maven exclusions are version-blind. When a version-ranged rule matches a transitive artifact, the whole
  groupId:artifactId is excluded from the carrying dependencies. When the range does *not* match the resolved version,
  the rule is a no-op for that occurrence.
- Dependencies of *plugins*, and entries in `<dependencyManagement>`, are not rewritten.

## Goals

Goal prefix: `relocator`.

- `relocator:list` — prints the configured replacement rules and, when the extension is active, the replacements applied
  to the current project.
- `relocator:help` — help for the plugin's goals.

## Disabling

Pass `-Drelocator.skip=true` (or set the environment variable `RELOCATOR_SKIP=true`) to skip replacement for a build.

## Building

### Toolchains

To generate the Maven toolchains file needed to run the integration tests:

```bash
./mvnw toolchains:generate-jdk-toolchains-xml -Dtoolchain.file=$HOME/.m2/toolchains.xml
```

Java 17 and the Maven wrapper:

```bash
./mvnw verify              # build + unit tests
./mvnw verify -Prun-its    # plus end-to-end integration tests (maven-invoker-plugin)
```

Integration test scenarios live under `src/it/`; each is a self-contained project with a `verify.groovy` asserting on
the resolved dependency list.

## Dependencies

Because the plugin runs as a build extension, its realm is filtered by Maven core: the artifacts core exports are
stripped from the extension realm and supplied by core instead. The authoritative list is `META-INF/maven/extension.xml`
inside `maven-core`. The tables below cross-reference that filter against the jars actually shipped in Apache Maven
**3.9.16** (`$MAVEN_HOME/lib` and `boot`), which is the version this plugin builds against (`${version.maven}`).

### Exported and shipped

These are safe to declare `provided` at exactly these versions — core always wins at runtime, so a different version in
your POM changes nothing but the compile classpath.

|                     GroupId:ArtifactId                     |       Version       |
|------------------------------------------------------------|---------------------|
| `org.apache.maven:maven-core`                              | 3.9.16              |
| `org.apache.maven:maven-model`                             | 3.9.16              |
| `org.apache.maven:maven-model-builder`                     | 3.9.16              |
| `org.apache.maven:maven-artifact`                          | 3.9.16              |
| `org.apache.maven:maven-plugin-api`                        | 3.9.16              |
| `org.apache.maven:maven-settings`                          | 3.9.16              |
| `org.apache.maven:maven-settings-builder`                  | 3.9.16              |
| `org.apache.maven:maven-repository-metadata`               | 3.9.16              |
| `org.apache.maven:maven-resolver-provider`                 | 3.9.16              |
| `org.apache.maven:maven-compat`                            | 3.9.16              |
| `org.apache.maven.resolver:maven-resolver-api`             | 1.9.27              |
| `org.apache.maven.resolver:maven-resolver-spi`             | 1.9.27              |
| `org.apache.maven.resolver:maven-resolver-impl`            | 1.9.27              |
| `org.apache.maven.resolver:maven-resolver-util`            | 1.9.27              |
| `org.apache.maven.resolver:maven-resolver-connector-basic` | 1.9.27              |
| `org.apache.maven.wagon:wagon-provider-api`                | 3.5.3               |
| `org.eclipse.sisu:org.eclipse.sisu.plexus`                 | 1.0.0               |
| `org.codehaus.plexus:plexus-classworlds`                   | 2.11.0 (in `boot/`) |
| `javax.inject:javax.inject`                                | 1                   |
| `javax.annotation:javax.annotation-api`                    | 1.3.2               |
| `org.slf4j:slf4j-api`                                      | 1.7.36              |
| `org.fusesource.jansi:jansi`                               | 2.4.3               |

The corresponding exported packages are `org.apache.maven.*`, `org.apache.maven.wagon.*`, `org.eclipse.aether.*`,
`org.codehaus.plexus.*`, `org.codehaus.classworlds`, `javax.inject.*`, `javax.annotation.*`, `org.slf4j.*`, and
`org.fusesource.jansi.*`.

### Exported but no longer shipped

`maven-toolchain` (its `org.apache.maven.toolchain` classes moved into `maven-core`), `maven-project`, `maven-profile`,
`maven-lifecycle`, `maven-artifact-manager`, `maven-plugin-descriptor`, `maven-plugin-registry`, `maven-monitor`,
`maven-error-diagnostics`, `maven-plugin-parameter-documenter`, `maven-aether-provider`, `plexus-container-default`,
`plexus-component-api`, `classworlds:classworlds`, `org.eclipse.aether:*`, `org.sonatype.aether:*`, and
`org.sonatype.sisu:sisu-inject-plexus` are Maven-2-era entries still named by the filter. Declaring one gets it dropped
from the extension realm *and* leaves nothing to supply it, which means `NoClassDefFoundError` at runtime.

### Shipped but not exported

These are on core's own classpath but invisible to an extension. Anything needed from this group has to be a
`compile`-scope dependency so it ships inside the plugin's own realm.

|              Jar               |     Version     |                                                                                Note                                                                                |
|--------------------------------|-----------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `plexus-utils`                 | 3.6.1           | only four classes are exported: `Xpp3Dom`, `XmlPullParser`, `XmlPullParserException`, `XmlSerializer` ([MNG-6965](https://issues.apache.org/jira/browse/MNG-6965)) |
| `maven-shared-utils`           | 3.4.2           | not exported at all                                                                                                                                                |
| `org.eclipse.sisu.inject`      | 1.0.0           | only `org.eclipse.sisu.plexus` is exported                                                                                                                         |
| `guice`                        | 5.1.0-classes   | deliberately hidden so plugins are portable JSR-330                                                                                                                |
| `guava`                        | 33.6.0-jre      |                                                                                                                                                                    |
| `asm`                          | 9.9.1           |                                                                                                                                                                    |
| `plexus-interpolation`         | 1.29            |                                                                                                                                                                    |
| `plexus-component-annotations` | 2.2.0           |                                                                                                                                                                    |
| `commons-cli`                  | 1.11.0          |                                                                                                                                                                    |
| `commons-codec`                | 1.21.0          |                                                                                                                                                                    |
| `httpclient` / `httpcore`      | 4.5.14 / 4.4.16 |                                                                                                                                                                    |
| `gson`                         | 2.13.2          |                                                                                                                                                                    |
| `jspecify`                     | 1.0.0           | annotations are `CLASS`-retention, so `provided` is still correct                                                                                                  |
| `wagon-file` / `wagon-http`    | 3.5.3           | providers are unexported on purpose so extensions can contribute their own                                                                                         |

This plugin itself only needs `org.apache.maven.*`, `org.eclipse.aether.*`, `javax.inject.*`, `org.slf4j` (via Lombok's
`@Slf4j`), and `Xpp3Dom` at runtime — all exported — so every Maven artifact it declares stays `provided`.

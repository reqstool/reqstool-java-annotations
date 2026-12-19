# reqstool-java-annotations

[![Commit Activity](https://img.shields.io/github/commit-activity/m/reqstool/reqstool-java-annotations?label=commits&style=for-the-badge)](https://github.com/reqstool/reqstool-java-annotations/pulse)
[![GitHub Issues](https://img.shields.io/github/issues/reqstool/reqstool-java-annotations?style=for-the-badge&logo=github)](https://github.com/reqstool/reqstool-java-annotations/issues)
[![License](https://img.shields.io/github/license/reqstool/reqstool-java-annotations?style=for-the-badge&logo=opensourceinitiative)](LICENSE)
[![Build](https://img.shields.io/github/actions/workflow/status/reqstool/reqstool-java-annotations/build.yml?style=for-the-badge&logo=github)](https://github.com/reqstool/reqstool-java-annotations/actions/workflows/build.yml)

Requirements traceability for developers and AI agents, from requirement to code to passing test.

reqstool-java-annotations provides the `@Requirements` and `@SVCs` annotations and an annotation processor that writes them to an `annotations.yml` file that [reqstool](https://reqstool.github.io/reqstool-client/) reads.

## Install

Requires JDK 25 or later. Add the dependency and register it as an annotation processor.

Maven:

```xml
<dependency>
    <groupId>io.github.reqstool</groupId>
    <artifactId>reqstool-java-annotations</artifactId>
    <version>VERSION</version>
</dependency>
```

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <version>3.16.0</version>
    <configuration>
        <annotationProcessorPaths>
            <path>
                <groupId>io.github.reqstool</groupId>
                <artifactId>reqstool-java-annotations</artifactId>
                <version>VERSION</version>
            </path>
        </annotationProcessorPaths>
    </configuration>
</plugin>
```

Gradle:

```groovy
dependencies {
    implementation 'io.github.reqstool:reqstool-java-annotations:VERSION'
    annotationProcessor 'io.github.reqstool:reqstool-java-annotations:VERSION'
    testImplementation 'io.github.reqstool:reqstool-java-annotations:VERSION'
    testAnnotationProcessor 'io.github.reqstool:reqstool-java-annotations:VERSION'
}
```

Replace `VERSION` with the latest release: [![Maven Central](https://img.shields.io/maven-central/v/io.github.reqstool/reqstool-java-annotations)](https://central.sonatype.com/artifact/io.github.reqstool/reqstool-java-annotations)

## Example

Mark the code that implements a requirement and the test that verifies it:

```java
@Requirements("REQ_001")
public String hello() {
    return "hello";
}

@Test
@SVCs("SVC_001")
void helloReturnsHello() {
    assertEquals("hello", new Greeter().hello());
}
```

The processor writes one `annotations.yml` per source set when you compile.
The [Maven](https://reqstool.github.io/reqstool-java-maven-plugin/) and [Gradle](https://reqstool.github.io/reqstool-java-gradle-plugin/) plugins collect them.

## Documentation

The [reqstool-java-annotations documentation](https://reqstool.github.io/reqstool-java-annotations/) covers installation, usage and troubleshooting.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

MIT. See [LICENSE](LICENSE).

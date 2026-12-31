// Copyright © LFV
package io.github.reqstool.processor;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.MatcherAssert.assertThat;
import io.github.reqstool.annotations.SVCs;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import javax.annotation.processing.AbstractProcessor;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Compile annotated sources and check the generated YAML. */
class AnnotationsProcessorTests {

	@TempDir
	Path tempDir;

	@Test
	@SVCs({ "SVC_ANNOTATIONS_002", "SVC_ANNOTATIONS_003" })
	void testRequirementsAnnotations() throws IOException {

		String javaFileResourceName = "java/RequirementsExample.java";
		String ymlFileResourceName = "yml/requirements_annotations.yml";
		String generatedFilePath = "/resources/annotations.yml";

		testAnnotationsProcessor(new RequirementsProcessor(), javaFileResourceName, ymlFileResourceName,
				generatedFilePath);
	}

	@Test
	@SVCs({ "SVC_ANNOTATIONS_002", "SVC_ANNOTATIONS_003" })
	void testSVCsAnnotations() throws IOException {

		String javaFileResourceName = "java/SVCsExample.java";
		String ymlFileResourceName = "yml/svcs_annotations.yml";
		String generatedFilePath = "/resources/annotations.yml";

		testAnnotationsProcessor(new SVCsProcessor(), javaFileResourceName, ymlFileResourceName, generatedFilePath);
	}

	@Test
	@SVCs("SVC_ANNOTATIONS_003")
	void linksImplementationLocationsRelativeToTheSourceRoot() throws IOException {
		String yaml = compileWithLinks(new RequirementsProcessor(), "RequirementsExample.java", tempDir);
		String base = "https://example.org/repo/blob/v1/source%20files/RequirementsExample.java#L";
		assertThat(yaml, containsString("sourceLink: \"" + base + "6\""));
		assertThat(yaml, containsString("sourceLink: \"" + base + "9\""));
		assertThat(yaml, containsString("sourceLink: \"" + base + "12\""));
		assertThat(yaml, not(containsString(tempDir.toString())));
	}

	@Test
	@SVCs("SVC_ANNOTATIONS_003")
	void linksTestMethods() throws IOException {
		String yaml = compileWithLinks(new SVCsProcessor(), "SVCsExample.java", tempDir);
		assertThat(yaml,
				containsString("sourceLink: \"https://example.org/repo/blob/v1/source%20files/SVCsExample.java#L9\""));
	}

	@Test
	void doesNotLinkFilesOutsideTheSourceRoot() throws IOException {
		String yaml = compileWithLinks(new SVCsProcessor(), "SVCsExample.java",
				Files.createDirectory(tempDir.resolve("other")));
		assertThat(yaml, not(containsString("sourceLink")));
		assertThat(yaml, containsString("SVCsExample.someMethod"));
	}

	private String compileWithLinks(AbstractProcessor processor, String fileName, Path sourceRoot) throws IOException {
		Path source = Files.createDirectory(tempDir.resolve("source files")).resolve(fileName);
		try (var input = getClass().getResourceAsStream("/java/" + fileName)) {
			Files.copy(input, source);
		}
		var compiler = ToolProvider.getSystemJavaCompiler();
		try (var files = compiler.getStandardFileManager(null, null, null)) {
			files.setLocationFromPaths(StandardLocation.SOURCE_OUTPUT, List.of(tempDir));
			var options = List.of("-proc:only", "-Areqstool.sourceBaseUrl=https://example.org/repo/blob/v1",
					"-Areqstool.sourceRoot=" + sourceRoot);
			var task = compiler.getTask(null, files, null, options, null, files.getJavaFileObjects(source));
			task.setProcessors(List.of(processor));
			assertThat(task.call(), is(true));
		}
		return Files.readString(tempDir.resolve("resources/annotations.yml"));
	}

	private void testAnnotationsProcessor(AbstractAnnotationsProcessor aap, String javaFileResourceName,
			String ymlFileResourceName, String generatedFilePath) throws IOException {
		// Given
		var compiler = ToolProvider.getSystemJavaCompiler();

		var diagnostics = new DiagnosticCollector<JavaFileObject>();

		var fileManager = compiler.getStandardFileManager(diagnostics, null, null);
		fileManager.setLocation(StandardLocation.CLASS_OUTPUT, Arrays.asList(tempDir.toFile()));
		fileManager.setLocation(StandardLocation.SOURCE_OUTPUT, Arrays.asList(tempDir.toFile()));

		ClassLoader classLoader = getClass().getClassLoader();
		File file = new File(classLoader.getResource(javaFileResourceName).getFile());

		var compilationUnits = fileManager.getJavaFileObjects(file);

		var task = compiler.getTask(null, fileManager, diagnostics, null, null, compilationUnits);

		task.setProcessors(Arrays.asList(new AbstractProcessor[] { aap }));

		// When
		boolean success = task.call();

		// Then
		for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
			System.out.println(diagnostic);
		}

		assertThat(success, is(true));

		File generatedFile = new File(tempDir.toFile() + generatedFilePath);
		File expectedFile = new File(classLoader.getResource(ymlFileResourceName).getFile());

		String generatedFileString = Files.readString(generatedFile.toPath());
		String expectedFileString = Files.readString(expectedFile.toPath());

		assertThat(generatedFileString, is(expectedFileString));
	}

}

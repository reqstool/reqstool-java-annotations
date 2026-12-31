// Copyright © LFV
package io.github.reqstool.processor;

import io.github.reqstool.annotations.Requirements;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import javax.tools.StandardLocation;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.sun.source.util.Trees;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;

public abstract class AbstractAnnotationsProcessor extends AbstractProcessor {

	public enum AnnotationTypes {

		REQUIREMENTS("implementations"), SVCS("tests");

		private String ymlElementKey;

		AnnotationTypes(String ymlElementKey) {
			this.ymlElementKey = ymlElementKey;
		}

		public String getYmlElementKey() {
			return ymlElementKey;
		}

	}

	private static final String YAML_LANG_SERVER_SCHEMA_INFO = "# yaml-language-server: $schema=https://raw.githubusercontent.com/reqstool/reqstool-client/main/src/reqstool/resources/schemas/v1/annotations.schema.json";

	private AnnotationTypes annotationTypes;

	@JsonPropertyOrder(alphabetic = true)
	private Map<String, List<Location>> annotationLocations;

	private static final String SOURCE_BASE_URL = "reqstool.sourceBaseUrl";

	private static final String SOURCE_ROOT = "reqstool.sourceRoot";

	private record Location(@JsonUnwrapped AnnotationInfo info,
			@JsonInclude(JsonInclude.Include.NON_NULL) String sourceLink) {
	}

	private Trees trees;

	private URI sourceBase;

	private Path sourceRoot;

	protected AbstractAnnotationsProcessor(AnnotationTypes requirementsAnnotationType) {
		this.annotationTypes = requirementsAnnotationType;
	}

	@Override
	public synchronized void init(ProcessingEnvironment processingEnv) {
		super.init(processingEnv);
		annotationLocations = new HashMap<>();
		var options = processingEnv.getOptions();
		if (options.containsKey(SOURCE_BASE_URL)) {
			try {
				String base = options.get(SOURCE_BASE_URL);
				if (base == null || base.isBlank()) {
					throw new IllegalArgumentException("Missing source base URL");
				}
				sourceBase = URI.create(base.endsWith("/") ? base : base + "/");
				String scheme = sourceBase.getScheme();
				if (sourceBase.getHost() == null || sourceBase.getRawQuery() != null
						|| sourceBase.getRawFragment() != null || sourceBase.getUserInfo() != null
						|| !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
					throw new IllegalArgumentException(
							"Expected an HTTP(S) URL without credentials, query or fragment");
				}
				String root = options.getOrDefault(SOURCE_ROOT, "");
				if (root == null) {
					throw new IllegalArgumentException("Missing source root");
				}
				sourceRoot = Path.of(root).toAbsolutePath().normalize();
				trees = Trees.instance(processingEnv);
			}
			catch (IllegalArgumentException ex) {
				processingEnv.getMessager()
					.printMessage(Diagnostic.Kind.ERROR, "Cannot configure source links: " + ex.getMessage());
			}
		}
	}

	@Override
	public Set<String> getSupportedOptions() {
		return Set.of(SOURCE_BASE_URL, SOURCE_ROOT);
	}

	private String sourceLink(Element element) {
		if (trees == null) {
			return null;
		}
		var path = trees.getPath(element);
		if (path == null) {
			return null;
		}
		var unit = path.getCompilationUnit();
		var uri = unit.getSourceFile().toUri();
		long position = trees.getSourcePositions().getStartPosition(unit, path.getLeaf());
		if (!"file".equals(uri.getScheme()) || position == Diagnostic.NOPOS || unit.getLineMap() == null) {
			return null;
		}
		Path file = Path.of(uri).normalize();
		if (!file.startsWith(sourceRoot)) {
			return null;
		}
		// Use URI escaping for spaces and non-ASCII names, never a local absolute path.
		URI relative = sourceRoot.toUri().relativize(file.toUri());
		if (relative.isAbsolute()) {
			return null;
		}
		return sourceBase.resolve(relative).toASCIIString() + "#L" + unit.getLineMap().getLineNumber(position);
	}

	@Override
	public SourceVersion getSupportedSourceVersion() {
		return SourceVersion.latestSupported();
	}

	@Override
	@Requirements({ "ANNOTATIONS_002" })
	public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
		if (roundEnv.processingOver()) {
			return exportToYAML();
		}

		processingEnv.getMessager().printMessage(Diagnostic.Kind.NOTE, "Processing annotations: " + annotations);

		for (TypeElement annotation : annotations) {

			Set<? extends Element> annotatedElements = roundEnv.getElementsAnnotatedWith(annotation);

			// for each annotated elemenet
			for (Element element : annotatedElements) {

				var annotationInfo = new AnnotationInfo(element.getEnclosingElement() + "." + element.getSimpleName(),
						element.getKind());
				var location = new Location(annotationInfo, sourceLink(element));

				// for each requirement id that this element has
				for (String requirementId : this.getAnnotationStrings(element)) {

					// get existing annotations for this requirement id
					List<Location> values = annotationLocations.get(requirementId);

					// create list, if no existing annotations for this requirement id
					values = (values == null ? new ArrayList<>() : values);
					values.add(location);

					// add details about element for this requirement id to result
					annotationLocations.put(requirementId, values);
				}
			}
		}

		return true;
	}

	abstract List<String> getAnnotationStrings(Element element);

	@Requirements({ "ANNOTATIONS_003" })
	private boolean exportToYAML() {

		Map<String, Object> result = new LinkedHashMap<>();

		var om = new ObjectMapper(new YAMLFactory().enable(YAMLGenerator.Feature.INDENT_ARRAYS_WITH_INDICATOR));

		om.configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

		try {
			FileObject file = processingEnv.getFiler()
				.createResource(StandardLocation.SOURCE_OUTPUT, "resources", "annotations.yml");

			try (Writer writer = new PrintWriter(
					new OutputStreamWriter(file.openOutputStream(), StandardCharsets.UTF_8))) {

				Map<String, Object> requirementAnnotationMap = new LinkedHashMap<>();
				requirementAnnotationMap.put(annotationTypes.getYmlElementKey(), annotationLocations);

				result.put("requirement_annotations", requirementAnnotationMap);

				processingEnv.getMessager()
					.printMessage(Diagnostic.Kind.NOTE, "Writing Requirements Annotations data to: " + file.getName());

				writer.write(YAML_LANG_SERVER_SCHEMA_INFO + "\n");

				// write serialized result
				om.writeValue(writer, result);
			}
		}
		catch (IOException ex) {
			processingEnv.getMessager()
				.printMessage(Diagnostic.Kind.ERROR, "Exporting @Requirements mapping to JSON failed:" + ex);

			return false;
		}

		return true;
	}

}

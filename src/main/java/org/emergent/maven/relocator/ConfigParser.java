package org.emergent.maven.relocator;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/**
 * Reads replacement rules and options from this plugin's {@code <configuration>} in a project's build plugins.
 */
public final class ConfigParser {

    public static final String PLUGIN_GROUP_ID = "org.emergent.maven.plugins";
    public static final String PLUGIN_ARTIFACT_ID = "relocator-maven-plugin";
    public static final String SKIP_PROPERTY = "relocator.skip";
    public static final String SKIP_ENV = "RELOCATOR_SKIP";
    public static final String REPLACE_DIRECT_ELEMENT = "replaceDirect";

    private ConfigParser() {
    }

    public static boolean isSkipped(MavenSession session) {
        String value = session.getUserProperties().getProperty(SKIP_PROPERTY);
        if (value == null) {
            value = System.getProperty(SKIP_PROPERTY);
        }
        if (value == null) {
            value = System.getenv(SKIP_ENV);
        }
        return Boolean.parseBoolean(value);
    }

    public static List<ReplacementRule> rulesFor(MavenProject project) {
        return configurationOf(project).map(ConfigParser::parseRules).orElse(List.of());
    }

    /**
     * Whether the direct pass is enabled for a project. Enabled unless {@code <replaceDirect>} is set to
     * {@code false} in the plugin configuration; transitive replacement is unaffected either way.
     */
    public static boolean isDirectReplacementEnabled(MavenProject project) {
        return configurationOf(project)
                .map(configuration -> configuration.getChild(REPLACE_DIRECT_ELEMENT))
                .map(Xpp3Dom::getValue)
                .map(value -> Boolean.parseBoolean(value.trim()))
                .orElse(true);
    }

    private static Optional<Xpp3Dom> configurationOf(MavenProject project) {
        return project.getBuildPlugins().stream()
                .filter(ConfigParser::isRelocatorPlugin)
                .findFirst()
                .map(plugin -> (Xpp3Dom) plugin.getConfiguration());
    }

    private static boolean isRelocatorPlugin(Plugin plugin) {
        return PLUGIN_GROUP_ID.equals(plugin.getGroupId()) && PLUGIN_ARTIFACT_ID.equals(plugin.getArtifactId());
    }

    private static List<ReplacementRule> parseRules(Xpp3Dom configuration) {
        Xpp3Dom replacements = configuration.getChild("replacements");
        if (replacements == null) {
            return List.of();
        }
        List<ReplacementRule> rules = new ArrayList<>();
        for (Xpp3Dom replacement : replacements.getChildren("replacement")) {
            rules.add(ReplacementRule.of(childValue(replacement, "source"), childValue(replacement, "target")));
        }
        return List.copyOf(rules);
    }

    private static String childValue(Xpp3Dom replacement, String name) {
        Xpp3Dom child = replacement.getChild(name);
        String value = child == null ? null : child.getValue();
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing <" + name + "> in <replacement> configuration");
        }
        return value.trim();
    }
}

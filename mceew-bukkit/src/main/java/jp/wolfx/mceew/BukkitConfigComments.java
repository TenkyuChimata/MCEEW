package jp.wolfx.mceew;

import jp.wolfx.mceew.i18n.ConfigComments;
import jp.wolfx.mceew.i18n.Language;
import org.yaml.snakeyaml.DumperOptions.ScalarStyle;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.events.Event;
import org.yaml.snakeyaml.events.ScalarEvent;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;

import java.io.StringReader;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Spigot 1.13 drops comments on save. Restore the current annotations by YAML path on migration. */
final class BukkitConfigComments {
    private final Set<String> bundledNotes = new HashSet<>();
    private final Map<String, StringBuilder> before = new LinkedHashMap<>();

    static String localize(String yaml, Language language) {
        ConfigComments comments = new ConfigComments();
        for (Event event : new Yaml().parse(new StringReader(yaml))) {
            if (event instanceof ScalarEvent) {
                comments.protectScalar(event.getStartMark().getLine(), event.getEndMark().getLine(),
                        event.getEndMark().getColumn());
            }
        }
        return comments.localize(yaml, language);
    }

    static String restore(String defaults, String original, String saved, Language language) {
        BukkitConfigComments comments = new BukkitConfigComments();
        comments.collect(defaults, true);
        comments.collect(original, false);
        TreeMap<Integer, String> keys = paths(saved);
        StringBuilder result = new StringBuilder();
        StringBuilder header = comments.before.remove("");
        if (header != null) result.append(header).append('\n');
        String[] lines = saved.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            StringBuilder note = comments.before.remove(keys.get(i));
            if (note != null) {
                // Bukkit can change indentation. A deeper comment would become part of a
                // preceding block scalar, including a template broadcast to players.
                String indent = lines[i].substring(0, lines[i].length() - lines[i].stripLeading().length());
                note.toString().lines().forEach(line -> result.append(indent).append(line).append('\n'));
            }
            result.append(lines[i]);
            if (i < lines.length - 1) result.append('\n');
        }
        // A retired key or a trailing note may have no destination in the new mapping.
        comments.before.values().forEach(result::append);
        return localize(result.toString(), language);
    }

    private void collect(String yaml, boolean bundled) {
        TreeMap<Integer, String> keys = paths(yaml);
        String[] lines = yaml.split("\\R", -1);
        // Mark the end of scalar data so hashes in quoted and multiline templates stay literal.
        int[] ends = new int[lines.length];
        for (Event event : new Yaml().parse(new StringReader(yaml))) {
            if (!(event instanceof ScalarEvent)) continue;
            int start = event.getStartMark().getLine();
            int end = event.getEndMark().getLine();
            ScalarStyle style = ((ScalarEvent) event).getScalarStyle();
            // A block indicator can have its own trailing comment, e.g. "message: |- # custom".
            if (style == ScalarStyle.LITERAL || style == ScalarStyle.FOLDED) start++;
            for (int i = start; i < end; i++) ends[i] = Integer.MAX_VALUE;
            if (end < lines.length) {
                ends[end] = lines[end].offsetByCodePoints(0, event.getEndMark().getColumn());
            }
        }
        for (int i = 0; i < lines.length; i++) {
            int hash = lines[i].indexOf('#', ends[i]);
            if (hash < 0) continue;
            String note = lines[i].substring(hash);
            String text = note.substring(1).trim();
            if (bundled) bundledNotes.add(text);
            else if (ConfigComments.isBundled(text) || bundledNotes.contains(text)) continue;
            Map.Entry<Integer, String> key = keys.ceilingEntry(i);
            String path = key == null ? "<end>" : key.getValue();
            if (i < keys.firstKey()) path = "";
            before.computeIfAbsent(path, ignored -> new StringBuilder()).append(note).append('\n');
        }
    }

    static boolean hasLanguageKey(String yaml) {
        Node root = new Yaml().compose(new StringReader(yaml));
        if (!(root instanceof MappingNode)) return false;
        for (NodeTuple pair : ((MappingNode) root).getValue()) {
            Node key = pair.getKeyNode();
            if (key instanceof ScalarNode && "language".equals(((ScalarNode) key).getValue())) return true;
        }
        return false;
    }

    private static TreeMap<Integer, String> paths(String yaml) {
        TreeMap<Integer, String> keys = new TreeMap<>();
        Node root = new Yaml().compose(new StringReader(yaml));
        collectPaths(root, "", keys, new HashSet<>());
        return keys;
    }

    private static void collectPaths(Node node, String prefix, Map<Integer, String> keys, Set<Node> seen) {
        if (!(node instanceof MappingNode) || !seen.add(node)) return;
        for (NodeTuple pair : ((MappingNode) node).getValue()) {
            if (!(pair.getKeyNode() instanceof ScalarNode)) continue;
            ScalarNode key = (ScalarNode) pair.getKeyNode();
            String path = prefix + key.getValue();
            keys.put(key.getStartMark().getLine(), path);
            collectPaths(pair.getValueNode(), path + ".", keys, seen);
        }
    }
}

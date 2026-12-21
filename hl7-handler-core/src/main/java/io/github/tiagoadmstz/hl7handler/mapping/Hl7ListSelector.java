package io.github.tiagoadmstz.hl7handler.mapping;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

/**
 * Selection rules of a {@code lista} directive: {@code onde}/{@code where} keeps the candidates whose
 * coordinates match, {@code exceto}/{@code except} drops them, and {@code unicoPor}/{@code uniqueBy} collapses
 * candidates that share a key into one, choosing the winner with {@code preferir}/{@code prefer} when present.
 * A pattern is a value where {@code *} matches any sequence of characters and every other character is literal.
 */
final class Hl7ListSelector {

    private final Map<String, List<Pattern>> keep;
    private final Map<String, List<Pattern>> drop;
    private final String keyCoordinate;
    private final String preferCoordinate;
    private final List<Pattern> preferPatterns;

    private Hl7ListSelector(Map<String, List<Pattern>> keep, Map<String, List<Pattern>> drop, String keyCoordinate,
            String preferCoordinate, List<Pattern> preferPatterns) {
        this.keep = keep;
        this.drop = drop;
        this.keyCoordinate = keyCoordinate;
        this.preferCoordinate = preferCoordinate;
        this.preferPatterns = preferPatterns;
    }

    /**
     * Compiles the selection rules of a list node and checks the load rules that do not depend on coordinate syntax.
     *
     * @param listNode the YAML list node, with {@code lista} and optionally the selection keys
     * @param path the YAML path of the list, used in error messages
     * @return the compiled selector; without selection keys it keeps every candidate
     * @throws Hl7MappingException if a condition, a pattern, a key or a preference is invalid
     */
    static Hl7ListSelector parse(Map<?, ?> listNode, String path) {
        Map<String, List<Pattern>> keep = conditionOf(listNode, path, "onde", "where");
        Map<String, List<Pattern>> drop = conditionOf(listNode, path, "exceto", "except");
        String keyCoordinate = coordinateOf(listNode, path, "unicoPor", "uniqueBy");
        String preferCoordinate = null;
        List<Pattern> preferPatterns = Collections.emptyList();
        if (hasKey(listNode, "preferir", "prefer")) {
            if (keyCoordinate == null) {
                throw new Hl7MappingException("'preferir' requires 'unicoPor' at '" + path + "'");
            }
            Map<String, List<Pattern>> preference = conditionOf(listNode, path, "preferir", "prefer");
            if (preference.size() != 1) {
                throw new Hl7MappingException("'preferir' must have exactly one coordinate at '" + path + "'");
            }
            Map.Entry<String, List<Pattern>> entry = preference.entrySet().iterator().next();
            preferCoordinate = entry.getKey();
            preferPatterns = entry.getValue();
        }
        return new Hl7ListSelector(keep, drop, keyCoordinate, preferCoordinate, preferPatterns);
    }

    /**
     * Tells whether this selector changes the candidates at all.
     *
     * @return {@code true} when a condition or a key is present
     */
    boolean hasRules() {
        return !keep.isEmpty() || !drop.isEmpty() || keyCoordinate != null;
    }

    /**
     * Returns every relative coordinate used by the selection rules, for syntax validation.
     *
     * @return the coordinates of {@code onde}, {@code exceto}, {@code unicoPor} and {@code preferir}, in declaration order
     */
    Set<String> coordinates() {
        Set<String> coordinates = new LinkedHashSet<>(keep.keySet());
        coordinates.addAll(drop.keySet());
        if (keyCoordinate != null) {
            coordinates.add(keyCoordinate);
        }
        if (preferCoordinate != null) {
            coordinates.add(preferCoordinate);
        }
        return coordinates;
    }

    /**
     * Returns the indexes of the candidates that survive the selection, in their original order.
     *
     * @param candidateCount the number of candidates, indexed from 0
     * @param valueOf returns the value of a candidate at a relative coordinate; {@code null} counts as empty
     * @return the sorted indexes of the kept candidates
     */
    List<Integer> select(int candidateCount, BiFunction<Integer, String, String> valueOf) {
        List<Integer> kept = new ArrayList<>();
        for (int index = 0; index < candidateCount; index++) {
            if (!hasRules() || isKept(index, valueOf)) {
                kept.add(index);
            }
        }
        if (keyCoordinate == null) {
            return kept;
        }
        return collapseByKey(kept, valueOf);
    }

    private boolean isKept(int index, BiFunction<Integer, String, String> valueOf) {
        if (!keep.isEmpty() && !matchesAll(keep, index, valueOf)) {
            return false;
        }
        return drop.isEmpty() || !matchesAll(drop, index, valueOf);
    }

    private List<Integer> collapseByKey(List<Integer> kept, BiFunction<Integer, String, String> valueOf) {
        Map<String, Integer> winners = new HashMap<>();
        Map<String, Integer> winnerRanks = new HashMap<>();
        List<Integer> result = new ArrayList<>();
        for (int index : kept) {
            String key = textOf(valueOf.apply(index, keyCoordinate));
            if (key.isEmpty()) {
                // An empty key identifies nothing, so the candidate is never collapsed
                result.add(index);
                continue;
            }
            int rank = rankOf(index, valueOf);
            // Strictly lower rank replaces the winner, so ties keep the first candidate of the message
            if (!winnerRanks.containsKey(key) || rank < winnerRanks.get(key)) {
                winners.put(key, index);
                winnerRanks.put(key, rank);
            }
        }
        result.addAll(winners.values());
        Collections.sort(result);
        return result;
    }

    private int rankOf(int index, BiFunction<Integer, String, String> valueOf) {
        if (preferCoordinate == null) {
            return 0;
        }
        String value = textOf(valueOf.apply(index, preferCoordinate));
        for (int rank = 0; rank < preferPatterns.size(); rank++) {
            if (preferPatterns.get(rank).matcher(value).matches()) {
                return rank;
            }
        }
        return preferPatterns.size();
    }

    private static boolean matchesAll(Map<String, List<Pattern>> condition, int index, BiFunction<Integer, String, String> valueOf) {
        for (Map.Entry<String, List<Pattern>> entry : condition.entrySet()) {
            String value = textOf(valueOf.apply(index, entry.getKey()));
            boolean matchesAny = entry.getValue().stream().anyMatch(pattern -> pattern.matcher(value).matches());
            if (!matchesAny) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, List<Pattern>> conditionOf(Map<?, ?> listNode, String path, String key, String alias) {
        if (!hasKey(listNode, key, alias)) {
            return Collections.emptyMap();
        }
        String name = nameOf(listNode, path, key, alias);
        Object raw = listNode.get(name);
        if (!(raw instanceof Map<?, ?>) || ((Map<?, ?>) raw).isEmpty()) {
            throw new Hl7MappingException("'" + name + "' must be a non-empty map of coordinate to pattern at '" + path + "'");
        }
        Map<String, List<Pattern>> condition = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
            String coordinate = requireCoordinate(String.valueOf(entry.getKey()), name, path);
            condition.put(coordinate, patternsOf(entry.getValue(), name, path));
        }
        return Collections.unmodifiableMap(condition);
    }

    private static List<Pattern> patternsOf(Object raw, String name, String path) {
        List<?> items = raw instanceof List<?> ? (List<?>) raw : Collections.singletonList(raw);
        if (items.isEmpty()) {
            throw new Hl7MappingException("'" + name + "' has an empty pattern list at '" + path + "'");
        }
        List<Pattern> patterns = new ArrayList<>(items.size());
        for (Object item : items) {
            if (!(item instanceof String) || ((String) item).trim().isEmpty()) {
                throw new Hl7MappingException("'" + name + "' has an empty or non-text pattern at '" + path + "'");
            }
            patterns.add(compile((String) item));
        }
        return Collections.unmodifiableList(patterns);
    }

    private static Pattern compile(String glob) {
        String[] pieces = glob.split("\\*", -1);
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < pieces.length; i++) {
            if (i > 0) {
                regex.append(".*");
            }
            if (!pieces[i].isEmpty()) {
                regex.append(Pattern.quote(pieces[i]));
            }
        }
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    private static String coordinateOf(Map<?, ?> listNode, String path, String key, String alias) {
        if (!hasKey(listNode, key, alias)) {
            return null;
        }
        String name = nameOf(listNode, path, key, alias);
        Object raw = listNode.get(name);
        return requireCoordinate(raw == null ? "" : String.valueOf(raw), name, path);
    }

    private static String requireCoordinate(String raw, String name, String path) {
        String clean = raw.trim();
        if (clean.isEmpty()) {
            throw new Hl7MappingException("'" + name + "' needs a coordinate at '" + path + "'");
        }
        return clean;
    }

    private static String nameOf(Map<?, ?> listNode, String path, String key, String alias) {
        if (listNode.containsKey(key) && listNode.containsKey(alias)) {
            throw new Hl7MappingException("'" + key + "' and '" + alias + "' cannot be used together at '" + path + "'");
        }
        return listNode.containsKey(key) ? key : alias;
    }

    private static boolean hasKey(Map<?, ?> listNode, String key, String alias) {
        return listNode.containsKey(key) || listNode.containsKey(alias);
    }

    private static String textOf(String value) {
        return value == null ? "" : value;
    }
}

package io.github.tiagoadmstz.hl7handler.mapping;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One entry of the {@code mascaras} (or {@code masks}) directive: a named format such as
 * {@code "{matricula:8}{vinculo:3}"} that must match the whole received value. A {@code {name:N}} element
 * accepts exactly N digits and is returned as a {@link Long}; {@code {name:N:texto}} accepts exactly N letters
 * or digits and is returned as text; any other character is a literal. Masks of the same directive must not be
 * able to accept the same value, because the first match would otherwise depend on their order.
 */
final class Hl7InputMask {

    static final String MASK_NAME_KEY = "mascara";
    static final String ORIGINAL_KEY = "original";

    private static final int DIGIT_SLOT = -1;
    private static final int ALNUM_SLOT = -2;
    private static final int MIN_SIZE = 1;
    private static final int MAX_SIZE = 18;
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_-]*");
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final Set<String> RESERVED_NAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(MASK_NAME_KEY, ORIGINAL_KEY)));
    private static final Set<String> TEXT_KINDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList("texto", "text")));
    private static final Set<String> ENTRY_KEYS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList("nome", "name", "formato", "format")));

    private final String name;
    private final StringBuilder regex = new StringBuilder();
    private final List<String> partNames = new ArrayList<>();
    private final List<Boolean> numericParts = new ArrayList<>();
    private final List<Integer> slots = new ArrayList<>();
    private final Pattern pattern;

    private Hl7InputMask(String name, String format, String path) {
        this.name = name;
        int index = 0;
        while (index < format.length()) {
            char current = format.charAt(index);
            if (current == '{') {
                index = appendPart(format, index, path);
            } else if (current == '}') {
                throw formatError("stray '}'", format, path);
            } else {
                appendLiteral(current);
                index++;
            }
        }
        if (partNames.isEmpty()) {
            throw formatError("no part", format, path);
        }
        this.pattern = Pattern.compile(regex.toString());
    }

    /**
     * Tells whether a coordinate node carries the mask directive under either of its names.
     *
     * @param node the YAML coordinate node
     * @return {@code true} when the node has {@code mascaras} or {@code masks}
     */
    static boolean isMaskNode(Map<?, ?> node) {
        return node.containsKey("mascaras") || node.containsKey("masks");
    }

    /**
     * Returns the value of the mask directive of a coordinate node.
     *
     * @param node the YAML coordinate node, with {@code mascaras} or {@code masks}
     * @return the raw list of mask entries
     */
    static Object masksOf(Map<?, ?> node) {
        return node.containsKey("mascaras") ? node.get("mascaras") : node.get("masks");
    }

    /**
     * Compiles the list of mask entries of one directive and checks every load rule, including ambiguity.
     *
     * @param masksNode the raw YAML list of mask entries
     * @param path the YAML path of the directive, used in error messages
     * @return the compiled masks in declaration order, unmodifiable
     * @throws Hl7MappingException if the list, an entry, a name or a format is invalid, or two masks are ambiguous
     */
    static List<Hl7InputMask> parseAll(Object masksNode, String path) {
        if (!(masksNode instanceof List<?>) || ((List<?>) masksNode).isEmpty()) {
            throw new Hl7MappingException("'mascaras' must be a non-empty list at '" + path + "'");
        }
        List<Hl7InputMask> masks = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (Object entry : (List<?>) masksNode) {
            Hl7InputMask mask = fromEntry(entry, path);
            if (!names.add(mask.name)) {
                throw new Hl7MappingException("Duplicate mask name '" + mask.name + "' at '" + path + "'");
            }
            masks.add(mask);
        }
        checkAmbiguity(masks, path);
        return Collections.unmodifiableList(masks);
    }

    /**
     * Returns the parts of this mask for a received value, or {@code null} when the whole value does not match.
     *
     * @param raw the received value
     * @return the parts in format order (numeric parts as {@link Long}), or {@code null} when there is no match
     */
    Map<String, Object> match(String raw) {
        Matcher matcher = pattern.matcher(raw);
        if (!matcher.matches()) {
            return null;
        }
        Map<String, Object> parts = new LinkedHashMap<>();
        for (int i = 0; i < partNames.size(); i++) {
            String value = matcher.group(i + 1);
            if (numericParts.get(i)) {
                parts.put(partNames.get(i), Long.valueOf(value));
            } else {
                parts.put(partNames.get(i), value);
            }
        }
        return parts;
    }

    /**
     * Applies the masks to a received value: the first mask that matches gives its parts, plus {@code mascara}
     * (its name) and {@code original}. When no mask matches, the result has {@code mascara} set to {@code null}.
     *
     * @param masks the compiled masks of the directive
     * @param raw the received value, not empty
     * @return a {@code LinkedHashMap} with the parts, {@code mascara} and {@code original}
     */
    static Object apply(List<Hl7InputMask> masks, String raw) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Hl7InputMask mask : masks) {
            Map<String, Object> parts = mask.match(raw);
            if (parts != null) {
                result.putAll(parts);
                result.put(MASK_NAME_KEY, mask.name);
                result.put(ORIGINAL_KEY, raw);
                return result;
            }
        }
        result.put(MASK_NAME_KEY, null);
        result.put(ORIGINAL_KEY, raw);
        return result;
    }

    private static Hl7InputMask fromEntry(Object entry, String path) {
        if (!(entry instanceof Map<?, ?>)) {
            throw new Hl7MappingException("Invalid 'mascaras' entry at '" + path + "'");
        }
        Map<?, ?> map = (Map<?, ?>) entry;
        for (Object key : map.keySet()) {
            if (!ENTRY_KEYS.contains(String.valueOf(key))) {
                throw new Hl7MappingException("Unknown key '" + key + "' in 'mascaras' entry at '" + path + "'");
            }
        }
        String name = requiredText(map, "nome", "name", path).trim();
        String format = requiredText(map, "formato", "format", path);
        return new Hl7InputMask(name, format, path);
    }

    private static String requiredText(Map<?, ?> entry, String primaryKey, String aliasKey, String path) {
        if (entry.containsKey(primaryKey) && entry.containsKey(aliasKey)) {
            throw new Hl7MappingException("'" + primaryKey + "' and '" + aliasKey + "' cannot be used together in 'mascaras' entry at '"
                    + path + "'");
        }
        Object value = entry.containsKey(primaryKey) ? entry.get(primaryKey) : entry.get(aliasKey);
        String text = value == null ? "" : String.valueOf(value);
        if (text.trim().isEmpty()) {
            throw new Hl7MappingException("'mascaras' entry requires '" + primaryKey + "' or '" + aliasKey + "' at '" + path + "'");
        }
        return text;
    }

    private static void checkAmbiguity(List<Hl7InputMask> masks, String path) {
        for (int i = 0; i < masks.size(); i++) {
            for (int j = i + 1; j < masks.size(); j++) {
                Hl7InputMask first = masks.get(i);
                Hl7InputMask second = masks.get(j);
                if (first.isAmbiguousWith(second)) {
                    throw new Hl7MappingException("Ambiguous masks '" + first.name + "' and '" + second.name + "' at '" + path + "'");
                }
            }
        }
    }

    private boolean isAmbiguousWith(Hl7InputMask other) {
        if (slots.size() != other.slots.size()) {
            return false;
        }
        for (int i = 0; i < slots.size(); i++) {
            if (!positionsCompatible(slots.get(i), other.slots.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean positionsCompatible(int first, int second) {
        if (first >= 0 && second >= 0) {
            return first == second;
        }
        if (first >= 0) {
            return slotAccepts(second, first);
        }
        if (second >= 0) {
            return slotAccepts(first, second);
        }
        return true;
    }

    private static boolean slotAccepts(int slot, int literal) {
        if (slot == DIGIT_SLOT) {
            return literal >= '0' && literal <= '9';
        }
        return (literal >= '0' && literal <= '9') || (literal >= 'A' && literal <= 'Z') || (literal >= 'a' && literal <= 'z');
    }

    private void appendLiteral(char literal) {
        regex.append(Pattern.quote(String.valueOf(literal)));
        slots.add((int) literal);
    }

    private int appendPart(String format, int start, String path) {
        int close = format.indexOf('}', start);
        int nested = format.indexOf('{', start + 1);
        if (close < 0 || (nested >= 0 && nested < close)) {
            throw formatError("unclosed '{'", format, path);
        }
        String[] fields = format.substring(start + 1, close).split(":", -1);
        if (fields.length != 2 && fields.length != 3) {
            throw formatError("malformed part", format, path);
        }
        String partName = fields[0];
        if (!IDENTIFIER.matcher(partName).matches()) {
            throw formatError("invalid part name '" + partName + "'", format, path);
        }
        if (RESERVED_NAMES.contains(partName)) {
            throw formatError("reserved part name '" + partName + "'", format, path);
        }
        if (partNames.contains(partName)) {
            throw formatError("duplicate part '" + partName + "'", format, path);
        }
        int size = parseSize(fields[1], partName, format, path);
        boolean numeric = fields.length == 2;
        if (!numeric && !TEXT_KINDS.contains(fields[2])) {
            throw formatError("unknown kind '" + fields[2] + "' in part '" + partName + "'", format, path);
        }
        if (numeric) {
            regex.append("([0-9]{").append(size).append("})");
        } else {
            regex.append("([A-Za-z0-9]{").append(size).append("})");
        }
        int slot = numeric ? DIGIT_SLOT : ALNUM_SLOT;
        for (int i = 0; i < size; i++) {
            slots.add(slot);
        }
        partNames.add(partName);
        numericParts.add(numeric);
        return close + 1;
    }

    private static int parseSize(String sizeText, String partName, String format, String path) {
        if (!DIGITS.matcher(sizeText).matches()) {
            throw formatError("non-numeric size '" + sizeText + "' in part '" + partName + "'", format, path);
        }
        int size = sizeText.length() > 2 ? MAX_SIZE + 1 : Integer.parseInt(sizeText);
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw formatError("size outside " + MIN_SIZE + ".." + MAX_SIZE + " in part '" + partName + "'", format, path);
        }
        return size;
    }

    private static Hl7MappingException formatError(String reason, String format, String path) {
        return new Hl7MappingException("Invalid mask format '" + format + "' (" + reason + ") at '" + path + "'");
    }
}

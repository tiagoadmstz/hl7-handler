package io.github.tiagoadmstz.hl7handler.fhir.writer;

import io.github.tiagoadmstz.hl7handler.mapping.Hl7MappingException;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates the block list and urn/path constructs of a FHIR montagem when the mapping is loaded.
 */
public final class FhirMontagemValidator {

    private static final String MONTAGEM = "montagem";
    private static final String POR_VERSAO = "porVersao";
    private static final String BY_VERSION = "byVersion";
    private static final String ITEM = "item";
    private static final String LIST = "lista";
    private static final String LIST_ALIAS = "list";
    private static final String IF = "se";
    private static final String IF_ALIAS = "if";
    private static final String URN = "urn";
    private static final String DATA_PREFIX = "$.";
    private static final String ITEM_PREFIX = "@.";
    private static final String URN_ITEM_PREFIX = "@";
    private static final Set<String> BLOCK_KEYS = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList(ITEM, LIST, LIST_ALIAS, IF, IF_ALIAS)));
    private static final List<String> RULE_SOURCE_KEYS = Collections.unmodifiableList(Arrays.asList("de", "path", "fallback"));

    private static final String MSG_BLOCK_NOT_MAP = "block must be a map at '%s'";
    private static final String MSG_UNKNOWN_BLOCK_KEY = "unknown block key '%s' at '%s'";
    private static final String MSG_BLOCK_WITHOUT_ITEM = "block without 'item' at '%s'";
    private static final String MSG_ITEM_NOT_MAP = "'item' must be a map at '%s'";
    private static final String MSG_LIST_NOT_DATA_PATH = "'lista' must be a '$.' path at '%s'";
    private static final String MSG_IF_NOT_PATH = "'se' must be a '$.' or '@.' path at '%s'";
    private static final String MSG_ITEM_PATH_OUTSIDE_LIST = "'@.' path used outside a 'lista' block at '%s'";
    private static final String MSG_URN_OUTSIDE_LIST = "'urn' with '@' used outside a 'lista' block at '%s'";
    private static final String MSG_EMPTY_URN = "empty 'urn' at '%s'";
    private static final String MSG_NESTED_LIST = "nested lists are not supported at '%s'";
    private static final String MSG_LIST_KEY_INDEXED = "block list key must not end with an index at '%s'";

    private FhirMontagemValidator() {
    }

    public static void validate(Map<String, Object> mappingConfig) {
        if (mappingConfig == null) {
            return;
        }
        Object montagem = mappingConfig.get(MONTAGEM);
        if (montagem instanceof Map<?, ?>) {
            validateMontagem((Map<?, ?>) montagem, MONTAGEM);
        }
        Object byVersion = mappingConfig.containsKey(POR_VERSAO) ? mappingConfig.get(POR_VERSAO) : mappingConfig.get(BY_VERSION);
        if (byVersion instanceof Map<?, ?>) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) byVersion).entrySet()) {
                if (entry.getValue() instanceof Map<?, ?>) {
                    validateMontagem((Map<?, ?>) entry.getValue(), POR_VERSAO + "." + entry.getKey());
                }
            }
        }
    }

    private static void validateMontagem(Map<?, ?> montagem, String basePath) {
        for (Map.Entry<?, ?> entry : montagem.entrySet()) {
            String entryPath = basePath + "." + entry.getKey();
            if (entry.getValue() instanceof List<?>) {
                if (String.valueOf(entry.getKey()).matches(".*\\[\\d+\\]")) {
                    throw new Hl7MappingException(String.format(MSG_LIST_KEY_INDEXED, entryPath));
                }
                validateBlockList((List<?>) entry.getValue(), entryPath);
            } else {
                validateRule(entry.getValue(), entryPath, false);
            }
        }
    }

    private static void validateBlockList(List<?> blocks, String path) {
        for (int i = 0; i < blocks.size(); i++) {
            validateBlock(blocks.get(i), path + "[" + i + "]");
        }
    }

    private static void validateBlock(Object block, String path) {
        if (!(block instanceof Map<?, ?>)) {
            throw new Hl7MappingException(String.format(MSG_BLOCK_NOT_MAP, path));
        }
        Map<?, ?> map = (Map<?, ?>) block;
        for (Object key : map.keySet()) {
            if (!BLOCK_KEYS.contains(String.valueOf(key))) {
                throw new Hl7MappingException(String.format(MSG_UNKNOWN_BLOCK_KEY, key, path));
            }
        }
        Object item = map.get(ITEM);
        if (item == null) {
            throw new Hl7MappingException(String.format(MSG_BLOCK_WITHOUT_ITEM, path));
        }
        if (!(item instanceof Map<?, ?>)) {
            throw new Hl7MappingException(String.format(MSG_ITEM_NOT_MAP, path));
        }
        Object lista = blockValue(map, LIST, LIST_ALIAS);
        if (lista != null && !isSourceWithPrefix(lista, DATA_PREFIX)) {
            throw new Hl7MappingException(String.format(MSG_LIST_NOT_DATA_PATH, path));
        }
        Object se = blockValue(map, IF, IF_ALIAS);
        if (se != null && !isSourceWithPrefix(se, DATA_PREFIX) && !isSourceWithPrefix(se, ITEM_PREFIX)) {
            throw new Hl7MappingException(String.format(MSG_IF_NOT_PATH, path));
        }
        if (se != null && isSourceWithPrefix(se, ITEM_PREFIX) && lista == null) {
            throw new Hl7MappingException(String.format(MSG_ITEM_PATH_OUTSIDE_LIST, path));
        }
        validateItem((Map<?, ?>) item, path + "." + ITEM, lista != null);
    }

    private static void validateItem(Map<?, ?> item, String basePath, boolean inList) {
        for (Map.Entry<?, ?> entry : item.entrySet()) {
            String entryPath = basePath + "." + entry.getKey();
            if (entry.getValue() instanceof List<?>) {
                throw new Hl7MappingException(String.format(MSG_NESTED_LIST, entryPath));
            }
            validateRule(entry.getValue(), entryPath, inList);
        }
    }

    private static void validateRule(Object rule, String path, boolean inList) {
        if (rule instanceof String) {
            if (isSourceWithPrefix(rule, ITEM_PREFIX) && !inList) {
                throw new Hl7MappingException(String.format(MSG_ITEM_PATH_OUTSIDE_LIST, path));
            }
            return;
        }
        if (rule instanceof List<?>) {
            throw new Hl7MappingException(String.format(MSG_NESTED_LIST, path));
        }
        if (rule instanceof Map<?, ?>) {
            validateRuleMap((Map<?, ?>) rule, path, inList);
        }
    }

    private static void validateRuleMap(Map<?, ?> rule, String path, boolean inList) {
        if (rule.containsKey(URN)) {
            validateUrn(rule.get(URN), path + "." + URN, inList);
        }
        for (String key : RULE_SOURCE_KEYS) {
            if (rule.containsKey(key)) {
                validateRule(rule.get(key), path + "." + key, inList);
            }
        }
    }

    private static void validateUrn(Object urn, String path, boolean inList) {
        String name = urn == null ? "" : String.valueOf(urn).trim();
        boolean itemScoped = name.startsWith(URN_ITEM_PREFIX);
        String refName = itemScoped ? name.substring(URN_ITEM_PREFIX.length()) : name;
        if (refName.isEmpty()) {
            throw new Hl7MappingException(String.format(MSG_EMPTY_URN, path));
        }
        if (itemScoped && !inList) {
            throw new Hl7MappingException(String.format(MSG_URN_OUTSIDE_LIST, path));
        }
    }

    private static Object blockValue(Map<?, ?> block, String key, String alias) {
        return block.containsKey(key) ? block.get(key) : block.get(alias);
    }

    private static boolean isSourceWithPrefix(Object value, String prefix) {
        return value instanceof String && ((String) value).startsWith(prefix);
    }
}

package io.github.tiagoadmstz.hl7handler.fhir.writer;

import io.github.tiagoadmstz.hl7handler.model.Hl7Message;
import io.github.tiagoadmstz.hl7handler.model.Hl7Segment;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Per-call state of one montagem run. Created for each write or convert call, so the transformer keeps no mutable state.
 */
final class FhirWriteContext {

    private final Map<String, Object> data;
    private final Object item;
    private final Hl7Message message;
    private final Hl7Segment segment;
    private final Map<String, String> rootUrns;
    private final Map<String, String> itemUrns;
    private final Supplier<String> idGenerator;

    private FhirWriteContext(
        Map<String, Object> data,
        Object item,
        Hl7Message message,
        Hl7Segment segment,
        Map<String, String> rootUrns,
        Map<String, String> itemUrns,
        Supplier<String> idGenerator
    ) {
        this.data = data;
        this.item = item;
        this.message = message;
        this.segment = segment;
        this.rootUrns = rootUrns;
        this.itemUrns = itemUrns;
        this.idGenerator = idGenerator;
    }

    static FhirWriteContext of(Map<String, Object> data, Hl7Message message, Hl7Segment segment, Supplier<String> idGenerator) {
        return new FhirWriteContext(data, null, message, segment, new HashMap<>(), null, idGenerator);
    }

    FhirWriteContext forItem(Object element) {
        return new FhirWriteContext(data, element, message, segment, rootUrns, new HashMap<>(), idGenerator);
    }

    Map<String, Object> data() {
        return data;
    }

    Object item() {
        return item;
    }

    Hl7Message message() {
        return message;
    }

    Hl7Segment segment() {
        return segment;
    }

    Map<String, String> rootUrns() {
        return rootUrns;
    }

    /** Returns the urn scope of the current list item, or null when the context is not inside a list block. */
    Map<String, String> itemUrns() {
        return itemUrns;
    }

    String nextId() {
        return idGenerator.get();
    }
}

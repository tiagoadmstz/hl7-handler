package io.github.tiagoadmstz.hl7handler.fhir;

import io.github.tiagoadmstz.hl7handler.Hl7Handler;
import io.github.tiagoadmstz.hl7handler.fhir.writer.FhirWriter;
import io.github.tiagoadmstz.hl7handler.mapping.Hl7MappingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FhirMontagemListTest {

    @Test
    @DisplayName("Deve resolver caminho aninhado $.a.b.c a partir da raiz do Map")
    void shouldResolveNestedDataPath() {
        String yaml = "familia: fhir\n" +
            "recurso: Observation\n" +
            "montagem:\n" +
            "  code.coding[0].code: \"$.exame.resultado.codigo\"\n";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exame", mapOf("resultado", mapOf("codigo", "150020")));

        String json = writerFor(yaml).write(data);

        assertThat(parse(json).get("code.coding[0].code")).isEqualTo("150020");
    }

    @Test
    @DisplayName("Deve resolver caminho com indice de lista $.sinais[0].codigo")
    void shouldResolveIndexedListPath() {
        String yaml = "familia: fhir\n" +
            "recurso: Observation\n" +
            "montagem:\n" +
            "  code.coding[0].code: \"$.sinais[0].codigo\"\n";

        String json = writerFor(yaml).write(pacienteComTresSinais());

        assertThat(parse(json).get("code.coding[0].code")).isEqualTo("150020");
    }

    @Test
    @DisplayName("Deve omitir o elemento quando o caminho de origem nao existe")
    void shouldOmitElementWhenPathIsMissing() {
        String yaml = "familia: fhir\n" +
            "recurso: Patient\n" +
            "montagem:\n" +
            "  resource.identifier[0].value: \"$.paciente.prontuario\"\n";

        String json = writerFor(yaml).write(new LinkedHashMap<>());

        assertThat(json).doesNotContain("identifier");
    }

    @Test
    @DisplayName("Deve gerar bloco unico seguido de um elemento por sinal da lista, na ordem da lista")
    void shouldBuildBundleWithSingleBlockAndOneEntryPerSignal() {
        FhirWriter writer = writerFor(bundleComBlocoUnicoELista());

        String json = writer.write(pacienteComTresSinais());
        FhirResource bundle = parse(json);

        assertThat(bundle.getAll("entry[*].resource.resourceType"))
            .containsExactly("Patient", "Observation", "Observation", "Observation");
        assertThat(bundle.get("entry[1].resource.code.coding[0].code")).isEqualTo("150020");
        assertThat(bundle.get("entry[3].resource.code.coding[0].code")).isEqualTo("150456");
    }

    @Test
    @DisplayName("Deve gerar apenas o bloco unico quando a lista esta vazia")
    void shouldSkipListBlockWhenListIsEmpty() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paciente", mapOf("prontuario", "PRT-0001"));
        data.put("sinais", Collections.emptyList());

        String json = writerFor(bundleComBlocoUnicoELista()).write(data);

        assertThat(parse(json).getAll("entry[*].resource.resourceType")).containsExactly("Patient");
    }

    @Test
    @DisplayName("Deve gerar apenas o bloco unico quando a lista nao existe")
    void shouldSkipListBlockWhenListIsMissing() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paciente", mapOf("prontuario", "PRT-0001"));

        String json = writerFor(bundleComBlocoUnicoELista()).write(data);

        assertThat(parse(json).getAll("entry[*].resource.resourceType")).containsExactly("Patient");
    }

    @Test
    @DisplayName("Deve omitir o bloco quando a condicao se resolve para vazio")
    void shouldOmitBlockWhenIfConditionIsEmpty() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  type: { valor: transaction }\n" +
            "  entry:\n" +
            "    - se: \"$.equipamento.id\"\n" +
            "      item:\n" +
            "        fullUrl: { urn: equipamento }\n" +
            "        resource.resourceType: { valor: Device }\n" +
            "        resource.identifier[0].value: \"$.equipamento.id\"\n";

        String json = writerFor(yaml).write(new LinkedHashMap<>());

        assertThat(json).doesNotContain("Device");
    }

    @Test
    @DisplayName("Deve manter na lista apenas os itens em que a condicao se @. esta preenchida")
    void shouldKeepOnlyItemsMatchingIfConditionInsideList() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  entry:\n" +
            "    - lista: \"$.sinais\"\n" +
            "      se: \"@.ativo\"\n" +
            "      item:\n" +
            "        resource.resourceType: { valor: Observation }\n" +
            "        resource.code.coding[0].code: \"@.codigo\"\n";

        String json = writerFor(yaml).write(pacienteComTresSinais());

        assertThat(parse(json).getAll("entry[*].resource.code.coding[0].code"))
            .containsExactly("150020", "147842");
    }

    @Test
    @DisplayName("Deve usar o mesmo id para a urn de paciente no Patient e em todas as referencias")
    void shouldShareRootUrnAcrossBlocks() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  type: { valor: transaction }\n" +
            "  entry:\n" +
            "    - item:\n" +
            "        fullUrl: { urn: paciente }\n" +
            "        resource.resourceType: { valor: Patient }\n" +
            "    - lista: \"$.sinais\"\n" +
            "      item:\n" +
            "        fullUrl: { urn: \"@sinal\" }\n" +
            "        resource.resourceType: { valor: Observation }\n" +
            "        resource.code.coding[0].code: \"@.codigo\"\n" +
            "        resource.subject.reference: { urn: paciente }\n";

        String json = writerFor(yaml).write(pacienteComTresSinais());
        FhirResource bundle = parse(json);
        String patientUrn = bundle.get("entry[0].fullUrl");

        assertThat(patientUrn).isEqualTo("urn:uuid:id-1");
        assertThat(bundle.getAll("entry[*].resource.subject.reference"))
            .containsExactly(patientUrn, patientUrn, patientUrn);
    }

    @Test
    @DisplayName("Deve gerar uma urn por item de lista e reutilizar a mesma dentro do item")
    void shouldCreateItemScopeUrnPerItem() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  entry:\n" +
            "    - lista: \"$.sinais\"\n" +
            "      item:\n" +
            "        fullUrl: { urn: \"@sinal\" }\n" +
            "        resource.resourceType: { valor: Observation }\n" +
            "        resource.derivedFrom[0].reference: { urn: \"@sinal\" }\n";

        String json = writerFor(yaml).write(pacienteComTresSinais());
        FhirResource bundle = parse(json);

        String firstUrn = bundle.get("entry[0].fullUrl");
        String secondUrn = bundle.get("entry[1].fullUrl");
        assertThat(bundle.get("entry[0].resource.derivedFrom[0].reference")).isEqualTo(firstUrn);
        assertThat(bundle.get("entry[1].resource.derivedFrom[0].reference")).isEqualTo(secondUrn);
        assertThat(secondUrn).isNotEqualTo(firstUrn);
    }

    @Test
    @DisplayName("Deve usar o mesmo id em uma referencia feita antes do bloco que declara a urn")
    void shouldReuseUrnDeclaredLaterInMontagem() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  entry:\n" +
            "    - lista: \"$.sinais\"\n" +
            "      item:\n" +
            "        resource.resourceType: { valor: Observation }\n" +
            "        resource.subject.reference: { urn: paciente }\n" +
            "    - item:\n" +
            "        fullUrl: { urn: paciente }\n" +
            "        resource.resourceType: { valor: Patient }\n";

        String json = writerFor(yaml).write(pacienteComTresSinais());
        FhirResource bundle = parse(json);

        String patientUrn = bundle.get("entry[3].fullUrl");
        assertThat(patientUrn).isEqualTo("urn:uuid:id-1");
        assertThat(bundle.getAll("entry[*].resource.subject.reference"))
            .containsExactly(patientUrn, patientUrn, patientUrn);
    }

    @Test
    @DisplayName("Deve nao adicionar elemento de lista cujos valores sao todos nulos")
    void shouldNotAddElementWhenAllValuesAreNull() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  entry:\n" +
            "    - lista: \"$.sinais\"\n" +
            "      item:\n" +
            "        resource.code.coding[0].code: \"@.codigo\"\n";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sinais", listOf(mapOf("valor", 98.5), mapOf("valor", 75.0)));

        String json = writerFor(yaml).write(data);

        assertThat(json).doesNotContain("entry");
    }

    @Test
    @DisplayName("Deve substituir a lista de blocos inteira pela sobreposicao porVersao R5")
    void shouldReplaceBlockListWithVersionOverride() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  type: { valor: transaction }\n" +
            "  entry:\n" +
            "    - item:\n" +
            "        resource.resourceType: { valor: Patient }\n" +
            "porVersao:\n" +
            "  R5:\n" +
            "    entry:\n" +
            "      - item:\n" +
            "          resource.resourceType: { valor: Device }\n";

        FhirWriter writer = Hl7Handler.fhir()
            .withMapping(yaml)
            .defaultVersion(FhirVersion.R5)
            .idGenerator(sequentialIds())
            .buildWriter();

        String json = writer.write(new LinkedHashMap<>());

        assertThat(parse(json).getAll("entry[*].resource.resourceType")).containsExactly("Device");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento um bloco sem item")
    void shouldRejectBlockWithoutItem() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  entry:\n" +
            "    - item:\n" +
            "        resource.resourceType: { valor: Patient }\n" +
            "    - lista: \"$.sinais\"\n";

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("montagem.entry[1]");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento caminho @. usado fora de uma lista")
    void shouldRejectItemPathOutsideList() {
        String yaml = "familia: fhir\n" +
            "recurso: Observation\n" +
            "montagem:\n" +
            "  code.coding[0].code: \"@.codigo\"\n";

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("montagem.code.coding[0].code");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento urn com @ usada fora de uma lista")
    void shouldRejectItemUrnOutsideList() {
        String yaml = "familia: fhir\n" +
            "recurso: Patient\n" +
            "montagem:\n" +
            "  fullUrl: { urn: \"@x\" }\n";

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("montagem.fullUrl.urn");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento lista de blocos aninhada dentro de um item")
    void shouldRejectNestedListInsideItem() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  entry:\n" +
            "    - item:\n" +
            "        resource.resourceType: { valor: Bundle }\n" +
            "        resource.contained:\n" +
            "          - resourceType: Patient\n";

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("nested lists are not supported");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento chave desconhecida em um bloco")
    void shouldRejectUnknownBlockKey() {
        String yaml = "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  entry:\n" +
            "    - item:\n" +
            "        resource.resourceType: { valor: Patient }\n" +
            "      repetir: 2\n";

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("unknown block key 'repetir'");
    }

    @Test
    @DisplayName("Deve manter a saida de montagem plana igual ao comportamento anterior")
    void shouldKeepFlatMontagemOutputUnchanged() {
        String yaml = "familia: fhir\n" +
            "recurso: Observation\n" +
            "montagem:\n" +
            "  status: \"$.status\"\n" +
            "  code.coding[0].code: \"$.codigo\"\n" +
            "  valueQuantity.value: { de: \"$.valor\", tipo: numero }\n" +
            "  valueQuantity.unit: \"$.unidade\"\n";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "final");
        data.put("codigo", "150020");
        data.put("valor", 98.5);
        data.put("unidade", "%");

        String json = writerFor(yaml).write(data);

        assertThat(json).contains("\"resourceType\" : \"Observation\"");
        assertThat(json).contains("\"status\" : \"final\"");
        assertThat(json).contains("\"code\" : \"150020\"");
        assertThat(json).contains("\"value\" : 98.5");
        assertThat(json).contains("\"unit\" : \"%\"");
    }

    private static Map<String, Object> mapOf(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return map;
    }

    private static List<Object> listOf(Object... items) {
        return Arrays.asList(items);
    }

    private static Supplier<String> sequentialIds() {
        AtomicInteger counter = new AtomicInteger();
        return () -> "id-" + counter.incrementAndGet();
    }

    private static FhirWriter writerFor(String yaml) {
        return Hl7Handler.fhir()
            .withMapping(yaml)
            .idGenerator(sequentialIds())
            .buildWriter();
    }

    private static FhirResource parse(String json) {
        return Hl7Handler.fhir().build().read(json).resource();
    }

    private static String bundleComBlocoUnicoELista() {
        return "familia: fhir\n" +
            "recurso: Bundle\n" +
            "montagem:\n" +
            "  type: { valor: transaction }\n" +
            "  entry:\n" +
            "    - item:\n" +
            "        fullUrl: { urn: paciente }\n" +
            "        resource.resourceType: { valor: Patient }\n" +
            "        resource.identifier[0].value: \"$.paciente.prontuario\"\n" +
            "    - lista: \"$.sinais\"\n" +
            "      item:\n" +
            "        fullUrl: { urn: \"@sinal\" }\n" +
            "        resource.resourceType: { valor: Observation }\n" +
            "        resource.code.coding[0].code: \"@.codigo\"\n" +
            "        resource.valueQuantity.value: { de: \"@.valor\", tipo: numero }\n" +
            "        resource.subject.reference: { urn: paciente }\n";
    }

    private static Map<String, Object> pacienteComTresSinais() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paciente", mapOf("prontuario", "PRT-0001"));
        data.put("sinais", listOf(
            mapOf("codigo", "150020", "valor", 98.5, "ativo", "S"),
            mapOf("codigo", "147842", "valor", 75.0, "ativo", "S"),
            mapOf("codigo", "150456", "valor", 36.5)));
        return data;
    }
}

package io.github.tiagoadmstz.hl7handler.fhir;

import io.github.tiagoadmstz.hl7handler.Hl7Handler;
import io.github.tiagoadmstz.hl7handler.fhir.writer.FhirWriter;
import io.github.tiagoadmstz.hl7handler.mapping.Hl7MappingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
        String yaml = """
            familia: fhir
            recurso: Observation
            montagem:
              code.coding[0].code: "$.exame.resultado.codigo"
            """;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exame", Map.of("resultado", Map.of("codigo", "150020")));

        String json = writerFor(yaml).write(data);

        assertThat(parse(json).get("code.coding[0].code")).isEqualTo("150020");
    }

    @Test
    @DisplayName("Deve resolver caminho com indice de lista $.sinais[0].codigo")
    void shouldResolveIndexedListPath() {
        String yaml = """
            familia: fhir
            recurso: Observation
            montagem:
              code.coding[0].code: "$.sinais[0].codigo"
            """;

        String json = writerFor(yaml).write(pacienteComTresSinais());

        assertThat(parse(json).get("code.coding[0].code")).isEqualTo("150020");
    }

    @Test
    @DisplayName("Deve omitir o elemento quando o caminho de origem nao existe")
    void shouldOmitElementWhenPathIsMissing() {
        String yaml = """
            familia: fhir
            recurso: Patient
            montagem:
              resource.identifier[0].value: "$.paciente.prontuario"
            """;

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
        data.put("paciente", Map.of("prontuario", "PRT-0001"));
        data.put("sinais", List.of());

        String json = writerFor(bundleComBlocoUnicoELista()).write(data);

        assertThat(parse(json).getAll("entry[*].resource.resourceType")).containsExactly("Patient");
    }

    @Test
    @DisplayName("Deve gerar apenas o bloco unico quando a lista nao existe")
    void shouldSkipListBlockWhenListIsMissing() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paciente", Map.of("prontuario", "PRT-0001"));

        String json = writerFor(bundleComBlocoUnicoELista()).write(data);

        assertThat(parse(json).getAll("entry[*].resource.resourceType")).containsExactly("Patient");
    }

    @Test
    @DisplayName("Deve omitir o bloco quando a condicao se resolve para vazio")
    void shouldOmitBlockWhenIfConditionIsEmpty() {
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              type: { valor: transaction }
              entry:
                - se: "$.equipamento.id"
                  item:
                    fullUrl: { urn: equipamento }
                    resource.resourceType: { valor: Device }
                    resource.identifier[0].value: "$.equipamento.id"
            """;

        String json = writerFor(yaml).write(new LinkedHashMap<>());

        assertThat(json).doesNotContain("Device");
    }

    @Test
    @DisplayName("Deve manter na lista apenas os itens em que a condicao se @. esta preenchida")
    void shouldKeepOnlyItemsMatchingIfConditionInsideList() {
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              entry:
                - lista: "$.sinais"
                  se: "@.ativo"
                  item:
                    resource.resourceType: { valor: Observation }
                    resource.code.coding[0].code: "@.codigo"
            """;

        String json = writerFor(yaml).write(pacienteComTresSinais());

        assertThat(parse(json).getAll("entry[*].resource.code.coding[0].code"))
            .containsExactly("150020", "147842");
    }

    @Test
    @DisplayName("Deve usar o mesmo id para a urn de paciente no Patient e em todas as referencias")
    void shouldShareRootUrnAcrossBlocks() {
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              type: { valor: transaction }
              entry:
                - item:
                    fullUrl: { urn: paciente }
                    resource.resourceType: { valor: Patient }
                - lista: "$.sinais"
                  item:
                    fullUrl: { urn: "@sinal" }
                    resource.resourceType: { valor: Observation }
                    resource.code.coding[0].code: "@.codigo"
                    resource.subject.reference: { urn: paciente }
            """;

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
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              entry:
                - lista: "$.sinais"
                  item:
                    fullUrl: { urn: "@sinal" }
                    resource.resourceType: { valor: Observation }
                    resource.derivedFrom[0].reference: { urn: "@sinal" }
            """;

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
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              entry:
                - lista: "$.sinais"
                  item:
                    resource.resourceType: { valor: Observation }
                    resource.subject.reference: { urn: paciente }
                - item:
                    fullUrl: { urn: paciente }
                    resource.resourceType: { valor: Patient }
            """;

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
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              entry:
                - lista: "$.sinais"
                  item:
                    resource.code.coding[0].code: "@.codigo"
            """;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sinais", List.of(Map.of("valor", 98.5), Map.of("valor", 75.0)));

        String json = writerFor(yaml).write(data);

        assertThat(json).doesNotContain("entry");
    }

    @Test
    @DisplayName("Deve substituir a lista de blocos inteira pela sobreposicao porVersao R5")
    void shouldReplaceBlockListWithVersionOverride() {
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              type: { valor: transaction }
              entry:
                - item:
                    resource.resourceType: { valor: Patient }
            porVersao:
              R5:
                entry:
                  - item:
                      resource.resourceType: { valor: Device }
            """;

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
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              entry:
                - item:
                    resource.resourceType: { valor: Patient }
                - lista: "$.sinais"
            """;

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("montagem.entry[1]");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento caminho @. usado fora de uma lista")
    void shouldRejectItemPathOutsideList() {
        String yaml = """
            familia: fhir
            recurso: Observation
            montagem:
              code.coding[0].code: "@.codigo"
            """;

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("montagem.code.coding[0].code");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento urn com @ usada fora de uma lista")
    void shouldRejectItemUrnOutsideList() {
        String yaml = """
            familia: fhir
            recurso: Patient
            montagem:
              fullUrl: { urn: "@x" }
            """;

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("montagem.fullUrl.urn");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento lista de blocos aninhada dentro de um item")
    void shouldRejectNestedListInsideItem() {
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              entry:
                - item:
                    resource.resourceType: { valor: Bundle }
                    resource.contained:
                      - resourceType: Patient
            """;

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("nested lists are not supported");
    }

    @Test
    @DisplayName("Deve rejeitar no carregamento chave desconhecida em um bloco")
    void shouldRejectUnknownBlockKey() {
        String yaml = """
            familia: fhir
            recurso: Bundle
            montagem:
              entry:
                - item:
                    resource.resourceType: { valor: Patient }
                  repetir: 2
            """;

        assertThatThrownBy(() -> writerFor(yaml))
            .isInstanceOf(Hl7MappingException.class)
            .hasMessageContaining("unknown block key 'repetir'");
    }

    @Test
    @DisplayName("Deve manter a saida de montagem plana igual ao comportamento anterior")
    void shouldKeepFlatMontagemOutputUnchanged() {
        String yaml = """
            familia: fhir
            recurso: Observation
            montagem:
              status: "$.status"
              code.coding[0].code: "$.codigo"
              valueQuantity.value: { de: "$.valor", tipo: numero }
              valueQuantity.unit: "$.unidade"
            """;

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
        return """
            familia: fhir
            recurso: Bundle
            montagem:
              type: { valor: transaction }
              entry:
                - item:
                    fullUrl: { urn: paciente }
                    resource.resourceType: { valor: Patient }
                    resource.identifier[0].value: "$.paciente.prontuario"
                - lista: "$.sinais"
                  item:
                    fullUrl: { urn: "@sinal" }
                    resource.resourceType: { valor: Observation }
                    resource.code.coding[0].code: "@.codigo"
                    resource.valueQuantity.value: { de: "@.valor", tipo: numero }
                    resource.subject.reference: { urn: paciente }
            """;
    }

    private static Map<String, Object> pacienteComTresSinais() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paciente", Map.of("prontuario", "PRT-0001"));
        data.put("sinais", List.of(
            Map.of("codigo", "150020", "valor", 98.5, "ativo", "S"),
            Map.of("codigo", "147842", "valor", 75.0, "ativo", "S"),
            Map.of("codigo", "150456", "valor", 36.5)));
        return data;
    }
}

package io.github.tiagoadmstz.hl7handler.fhir;

import io.github.tiagoadmstz.hl7handler.Hl7Handler;
import io.github.tiagoadmstz.hl7handler.TestResources;
import io.github.tiagoadmstz.hl7handler.model.Hl7Message;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FhirV2MonitorConversionTest {

    private static final String SAMPLE = "/samples/monitor/oru-spotcheck-multiparam-v26.hl7";

    private static final String MAPPING = """
        familia: fhir
        origem: v2
        recurso: Bundle
        tipo: transaction
        """;

    private static FhirResource sampleBundle() {
        return convert(TestResources.read(SAMPLE));
    }

    private static FhirResource convert(String v2) {
        Hl7Message message = Hl7Handler.reader().from(v2).toMessage();
        return Hl7Handler.fhir()
            .withMapping(MAPPING)
            .convert(message);
    }

    @Test
    @DisplayName("Deve converter a unidade MDC mm[Hg] do OBX-6 para UCUM")
    void shouldConvertMdcPressureUnitToUcum() {
        FhirResource bundle = sampleBundle();

        assertThat(bundle.get("entry[2].resource.valueQuantity.value")).isEqualTo("119");
        assertThat(bundle.get("entry[2].resource.valueQuantity.unit")).isEqualTo("mm[Hg]");
        assertThat(bundle.get("entry[2].resource.valueQuantity.system")).isEqualTo("http://unitsofmeasure.org");
        assertThat(bundle.get("entry[2].resource.valueQuantity.code")).isEqualTo("mm[Hg]");
    }

    @Test
    @DisplayName("Deve mapear OBX de tipo CNE para valueCodeableConcept sem valueQuantity")
    void shouldMapCneValueToCodeableConcept() {
        FhirResource bundle = sampleBundle();

        assertThat(bundle.get("entry[6].resource.valueCodeableConcept.coding[0].code")).isEqualTo("60001");
        assertThat(bundle.get("entry[6].resource.valueCodeableConcept.coding[0].display")).isEqualTo("FICT_POS_SITTING");
        assertThat(bundle.get("entry[6].resource.valueCodeableConcept.coding[0].system")).isEmpty();
        assertThat(bundle.get("entry[6].resource.valueQuantity")).isEmpty();
    }

    @Test
    @DisplayName("Deve mapear OBX de tipo ST para valueString com quebra de linha")
    void shouldMapStValueToStringWithLineBreak() {
        FhirResource bundle = sampleBundle();

        String text = bundle.get("entry[35].resource.valueString");
        assertThat(text).startsWith("**Title**NEWS2");
        assertThat(text).contains("\n");
        assertThat(bundle.get("entry[35].resource.valueQuantity")).isEmpty();
    }

    @Test
    @DisplayName("Deve usar o sistema MDC do OBX-3 no código da Observation")
    void shouldUseMdcSystemForObservationCode() {
        FhirResource bundle = sampleBundle();

        assertThat(bundle.get("entry[2].resource.code.coding[0].code")).isEqualTo("150021");
        assertThat(bundle.get("entry[2].resource.code.coding[0].system")).isEqualTo("urn:iso:std:iso:11073:10101");
    }

    @Test
    @DisplayName("Deve omitir o sistema de código de nome privado 99FICT no OBX-5")
    void shouldOmitSystemForPrivateCodingSystem() {
        FhirResource bundle = sampleBundle();

        assertThat(bundle.get("entry[6].resource.valueCodeableConcept.coding[0].system")).isEmpty();
    }

    @Test
    @DisplayName("Deve converter a unidade MDC_DIM_DIMLESS para 1")
    void shouldConvertDimensionlessUnitToOne() {
        FhirResource bundle = sampleBundle();

        assertThat(bundle.get("entry[11].resource.valueQuantity.value")).isEqualTo("3");
        assertThat(bundle.get("entry[11].resource.valueQuantity.unit")).isEqualTo("1");
    }

    @Test
    @DisplayName("Deve mapear nome, nascimento, sexo, tipo e emissor do paciente")
    void shouldMapPatientNameBirthDateGenderAndIdentifierDetails() {
        String v2 = "MSH|^~\\&|MON|ICU|||20261119100000||ORU^R01|1|P|2.6\r"
            + "PID|||123^^^HOSP_FICT^PI||SOBRENOME^NOME^MEIO||19800201|F\r"
            + "OBX|1|NM|150456^MDC_PULS_OXIM_SAT_O2^MDC||98|262688^MDC_DIM_PERCENT^MDC|||||R\r";

        FhirResource bundle = convert(v2);

        assertThat(bundle.get("entry[0].resource.name[0].family")).isEqualTo("SOBRENOME");
        assertThat(bundle.get("entry[0].resource.name[0].given[0]")).isEqualTo("NOME");
        assertThat(bundle.get("entry[0].resource.name[0].given[1]")).isEqualTo("MEIO");
        assertThat(bundle.get("entry[0].resource.birthDate")).isEqualTo("1980-02-01");
        assertThat(bundle.get("entry[0].resource.gender")).isEqualTo("female");
        assertThat(bundle.get("entry[0].resource.identifier[0].type.coding[0].code")).isEqualTo("PI");
        assertThat(bundle.get("entry[0].resource.identifier[0].assigner.display")).isEqualTo("HOSP_FICT");
    }

    @Test
    @DisplayName("Deve manter o nome da unidade desconhecida e omitir system e code")
    void shouldKeepUnknownUnitNameWithoutSystem() {
        String v2 = "MSH|^~\\&|MON|ICU|||20261119100000||ORU^R01|1|P|2.6\r"
            + "PID|||123^^^HOSP_FICT^PI||SOBRENOME^NOME||19800201|F\r"
            + "OBX|1|NM|150456^MDC_PULS_OXIM_SAT_O2^MDC||98|999999^FICT_UNIT^99FICT|||||R\r";

        FhirResource bundle = convert(v2);

        assertThat(bundle.get("entry[2].resource.valueQuantity.unit")).isEqualTo("FICT_UNIT");
        assertThat(bundle.get("entry[2].resource.valueQuantity.system")).isEmpty();
        assertThat(bundle.get("entry[2].resource.valueQuantity.code")).isEmpty();
    }

    @Test
    @DisplayName("Deve mapear o OBX-4 para Observation.identifier")
    void shouldMapObxSubIdToObservationIdentifier() {
        String v2 = "MSH|^~\\&|MON|ICU|||20261119100000||ORU^R01|1|P|2.6\r"
            + "PID|||123^^^HOSP_FICT^PI||SOBRENOME^NOME||19800201|F\r"
            + "OBX|1|NM|150456^MDC_PULS_OXIM_SAT_O2^MDC|1.3.1.149530|98|262688^MDC_DIM_PERCENT^MDC|||||R\r";

        FhirResource bundle = convert(v2);

        assertThat(bundle.get("entry[2].resource.identifier[0].value")).isEqualTo("1.3.1.149530");
    }

    @Test
    @DisplayName("Deve omitir Observation.identifier quando o OBX-4 está vazio")
    void shouldOmitObservationIdentifierWhenObxSubIdIsEmpty() {
        String v2 = "MSH|^~\\&|MON|ICU|||20261119100000||ORU^R01|1|P|2.6\r"
            + "PID|||123^^^HOSP_FICT^PI||SOBRENOME^NOME||19800201|F\r"
            + "OBX|1|NM|150456^MDC_PULS_OXIM_SAT_O2^MDC||98|262688^MDC_DIM_PERCENT^MDC|||||R\r";

        FhirResource bundle = convert(v2);

        assertThat(bundle.get("entry[2].resource.identifier")).isEmpty();
    }

    @Test
    @DisplayName("Deve mapear o OBX-16 apenas com o id como performer Practitioner sem display")
    void shouldMapObxResponsibleObserverIdAsPractitionerPerformerWithoutDisplay() {
        String v2 = "MSH|^~\\&|MON|ICU|||20261119100000||ORU^R01|1|P|2.6\r"
            + "PID|||123^^^HOSP_FICT^PI||SOBRENOME^NOME||19800201|F\r"
            + "OBX|1|NM|150456^MDC_PULS_OXIM_SAT_O2^MDC||98|262688^MDC_DIM_PERCENT^MDC|||||R|||||00032810009\r";

        FhirResource bundle = convert(v2);

        assertThat(bundle.get("entry[2].resource.performer[0].type")).isEqualTo("Practitioner");
        assertThat(bundle.get("entry[2].resource.performer[0].identifier.value")).isEqualTo("00032810009");
        assertThat(bundle.get("entry[2].resource.performer[0].display")).isEmpty();
    }

    @Test
    @DisplayName("Deve montar o display do performer com nome e sobrenome do OBX-16")
    void shouldMapObxResponsibleObserverNameAsPerformerDisplay() {
        String v2 = "MSH|^~\\&|MON|ICU|||20261119100000||ORU^R01|1|P|2.6\r"
            + "PID|||123^^^HOSP_FICT^PI||SOBRENOME^NOME||19800201|F\r"
            + "OBX|1|NM|150456^MDC_PULS_OXIM_SAT_O2^MDC||98|262688^MDC_DIM_PERCENT^MDC|||||R|||||00032810009^SOUZA^ANA\r";

        FhirResource bundle = convert(v2);

        assertThat(bundle.get("entry[2].resource.performer[0].identifier.value")).isEqualTo("00032810009");
        assertThat(bundle.get("entry[2].resource.performer[0].display")).isEqualTo("ANA SOUZA");
    }

    @Test
    @DisplayName("Deve omitir performer quando o OBX-16 está ausente")
    void shouldOmitPerformerWhenObxResponsibleObserverIsAbsent() {
        String v2 = "MSH|^~\\&|MON|ICU|||20261119100000||ORU^R01|1|P|2.6\r"
            + "PID|||123^^^HOSP_FICT^PI||SOBRENOME^NOME||19800201|F\r"
            + "OBX|1|NM|150456^MDC_PULS_OXIM_SAT_O2^MDC||98|262688^MDC_DIM_PERCENT^MDC|||||R\r";

        FhirResource bundle = convert(v2);

        assertThat(bundle.get("entry[2].resource.performer")).isEmpty();
    }
}

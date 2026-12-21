package io.github.tiagoadmstz.hl7handler;

import io.github.tiagoadmstz.hl7handler.api.Hl7Processor;
import io.github.tiagoadmstz.hl7handler.mapping.Hl7MappingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Filtro e prioridade em listas do mapeamento YAML")
class Hl7ListSelectorTest {

    private static final String HEADER = "MSH|^~\\&|LAB_FICT|FAC_FICT|||20261219120000||ORU^R01|MSG001|P|2.6\r"
            + "PID|1||12345^^^FICT^MR||SILVA^MARIA||||||||(11)99999-1111^PRN~(11)88888-2222^ORG\r";

    private static final String TEMPERATURA = "OBX|1|NM|149001^TEMP_FICT^99FICT|1.1.27.149001|36.5|cel";
    private static final String FREQ_CARD_1_3 = "OBX|2|NM|149530^FREQ_CARD_FICT^99FICT|1.3.1.149530|89|bpm";
    private static final String FREQ_RESP_1_33 = "OBX|3|NM|151562^FREQ_RESP_FICT^99FICT|1.33.1.151562|18|rpm";
    private static final String FREQ_CARD_1_33 = "OBX|4|NM|149530^FREQ_CARD_FICT^99FICT|1.33.1.149530|91|bpm";
    private static final String FREQ_RESP_1_43 = "OBX|5|NM|151562^FREQ_RESP_FICT^99FICT|1.43.1.151562|20|rpm";
    private static final String SEM_CODIGO = "OBX|6|NM||1.43.1.160000|7|ml";

    private static String oru(String... obxSegments) {
        StringBuilder message = new StringBuilder(HEADER);
        for (String obx : obxSegments) {
            message.append(obx).append('\r');
        }
        return message.toString();
    }

    private static String listaObx(String... regras) {
        StringBuilder yaml = new StringBuilder("mappings:\n  sinais:\n    lista: \"OBX[*]\"\n");
        for (String regra : regras) {
            yaml.append("    ").append(regra).append('\n');
        }
        yaml.append("    item:\n      codigo: \"3.1\"\n      valor: \"5\"\n");
        return yaml.toString();
    }

    private static List<Object> valores(String yaml, String message) {
        Hl7Processor processor = Hl7Handler.builder().withMappingContent(yaml).build();
        List<?> sinais = (List<?>) processor.read(message).toMap().get("sinais");
        List<Object> valores = new ArrayList<>();
        for (Object sinal : sinais) {
            valores.add(((Map<?, ?>) sinal).get("valor"));
        }
        return valores;
    }

    @Test
    @DisplayName("Deve manter apenas os itens que casam com onde")
    void shouldKeepOnlyItemsMatchingOnde() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);

        assertThat(valores(listaObx("onde: { \"4\": \"1.33.*\" }"), message)).containsExactly("18", "91");
    }

    @Test
    @DisplayName("Deve manter o item que casa com qualquer padrão da lista de onde")
    void shouldKeepItemsMatchingAnyPatternOfOndeList() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);

        assertThat(valores(listaObx("onde: { \"4\": [\"1.3.*\", \"1.43.*\"] }"), message)).containsExactly("89", "20");
    }

    @Test
    @DisplayName("Deve exigir todas as coordenadas de onde")
    void shouldRequireAllOndeCoordinates() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);

        assertThat(valores(listaObx("onde: { \"4\": \"1.33.*\", \"3.1\": \"149530\" }"), message)).containsExactly("91");
    }

    @Test
    @DisplayName("Deve descartar os itens que casam com exceto pelo prefixo")
    void shouldDropItemsMatchingExceto() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);

        assertThat(valores(listaObx("exceto: { \"4\": \"1.33.*\" }"), message)).containsExactly("36.5", "89", "20");
    }

    @Test
    @DisplayName("Deve aplicar onde e exceto juntos")
    void shouldApplyOndeAndExceptoTogether() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);

        assertThat(valores(listaObx("onde: { \"3.1\": \"149530\" }", "exceto: { \"4\": \"1.33.*\" }"), message))
                .containsExactly("89");
    }

    @Test
    @DisplayName("Deve manter o primeiro item da mensagem quando não há preferir")
    void shouldKeepFirstItemOfKeyWithoutPreferir() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);

        assertThat(valores(listaObx("unicoPor: \"3.1\""), message)).containsExactly("36.5", "89", "18");
    }

    @Test
    @DisplayName("Deve preferir o item que casa com o padrão de preferir mesmo quando vem depois")
    void shouldPreferItemMatchingPreferirEvenWhenItComesLater() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);
        String yaml = listaObx("unicoPor: \"3.1\"",
                "preferir: { \"4\": [\"1.1.*\", \"1.2.*\", \"1.3.*\", \"1.43.*\"] }");

        assertThat(valores(yaml, message)).containsExactly("36.5", "89", "20");
    }

    @Test
    @DisplayName("Deve classificar por último o item que não casa com nenhum padrão de preferir")
    void shouldRankItemMatchingNoPatternLast() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);
        String yaml = listaObx("unicoPor: \"3.1\"", "preferir: { \"4\": [\"1.43.*\"] }");

        assertThat(valores(yaml, message)).containsExactly("36.5", "89", "20");
    }

    @Test
    @DisplayName("Deve manter itens com chave vazia sem colapsá-los")
    void shouldNotDropItemWithEmptyKey() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43, SEM_CODIGO);

        assertThat(valores(listaObx("unicoPor: \"3.1\""), message)).containsExactly("36.5", "89", "18", "7");
    }

    @Test
    @DisplayName("Deve devolver os vencedores na ordem da mensagem e não na ordem de preferir")
    void shouldKeepMessageOrderNotPreferenceOrder() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);
        String yaml = listaObx("unicoPor: \"3.1\"", "preferir: { \"4\": [\"1.43.*\", \"1.3.*\"] }");

        assertThat(valores(yaml, message)).containsExactly("36.5", "89", "20");
    }

    @Test
    @DisplayName("Deve filtrar repetições de campo PID.13 pelo componente 2")
    void shouldSelectFieldRepetitionsWithOnde() {
        String message = oru(TEMPERATURA);
        String yaml = "mappings:\n"
                + "  telefones:\n"
                + "    lista: \"PID.13[*]\"\n"
                + "    onde: { \"2\": \"PRN\" }\n"
                + "    item:\n"
                + "      numero: \"PID.13[*].1\"\n";

        Hl7Processor processor = Hl7Handler.builder().withMappingContent(yaml).build();
        List<?> telefones = (List<?>) processor.read(message).toMap().get("telefones");

        assertThat(telefones).hasSize(1);
        assertThat(((Map<?, ?>) telefones.get(0)).get("numero")).isEqualTo("(11)99999-1111");
    }

    @Test
    @DisplayName("Deve substituir exceto pela sobreposição porVersao")
    void shouldReplaceExceptoWithVersionOverlay() {
        String message = oru(TEMPERATURA, FREQ_CARD_1_3, FREQ_RESP_1_33, FREQ_CARD_1_33, FREQ_RESP_1_43);
        String yaml = "mappings:\n"
                + "  sinais:\n"
                + "    lista: \"OBX[*]\"\n"
                + "    exceto: { \"4\": \"1.33.*\" }\n"
                + "    item:\n"
                + "      codigo: \"3.1\"\n"
                + "      valor: \"5\"\n"
                + "porVersao:\n"
                + "  \"2.6\":\n"
                + "    sinais:\n"
                + "      exceto: { \"4\": \"1.43.*\" }\n";

        assertThat(valores(yaml, message)).containsExactly("36.5", "89", "18", "91");
    }

    @Test
    @DisplayName("Deve rejeitar preferir sem unicoPor na carga")
    void shouldRejectPreferirWithoutUnicoPor() {
        String yaml = listaObx("preferir: { \"4\": [\"1.3.*\"] }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("'preferir' requires 'unicoPor'");
    }

    @Test
    @DisplayName("Deve rejeitar preferir com mais de uma coordenada na carga")
    void shouldRejectPreferirWithTwoCoordinates() {
        String yaml = listaObx("unicoPor: \"3.1\"", "preferir: { \"4\": [\"1.3.*\"], \"3.1\": [\"149530\"] }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("'preferir' must have exactly one coordinate");
    }

    @Test
    @DisplayName("Deve rejeitar condição vazia na carga")
    void shouldRejectEmptyCondition() {
        String yaml = listaObx("onde: {}");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("'onde' must be a non-empty map");
    }

    @Test
    @DisplayName("Deve rejeitar padrão vazio na carga")
    void shouldRejectEmptyPattern() {
        String yaml = listaObx("onde: { \"4\": \"\" }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("'onde' has an empty or non-text pattern");
    }

    @Test
    @DisplayName("Deve rejeitar coordenada inválida na carga")
    void shouldRejectInvalidCoordinate() {
        String yaml = listaObx("onde: { \"4x\": \"1.33.*\" }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("Invalid HL7 coordinate '4x'");
    }

    @Test
    @DisplayName("Deve rejeitar uma chave junto com o seu alias na carga")
    void shouldRejectKeyWithItsAlias() {
        String yaml = listaObx("onde: { \"4\": \"1.33.*\" }", "where: { \"4\": \"1.43.*\" }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("'onde' and 'where' cannot be used together");
    }
}

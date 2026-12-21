package io.github.tiagoadmstz.hl7handler;

import io.github.tiagoadmstz.hl7handler.api.Hl7Processor;
import io.github.tiagoadmstz.hl7handler.mapping.Hl7MappingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Máscaras de entrada no mapeamento YAML")
class Hl7InputMaskTest {

    private static final String HEADER = "MSH|^~\\&|LAB_FICT|FAC_FICT|||20261119120000||ORU^R01|MSG001|P|2.6\r"
            + "PID|1||12345^^^FICT^MR||SILVA^MARIA\r";

    private static final String MAPEAMENTO_COM_MASCARAS = "mappings:\n"
            + "  sinais:\n"
            + "    lista: \"OBX[*]\"\n"
            + "    item:\n"
            + "      profissional:\n"
            + "        hl7: \"16.1\"\n"
            + "        mascaras:\n";

    private static String oru(String... obxSegments) {
        StringBuilder message = new StringBuilder(HEADER);
        for (String obx : obxSegments) {
            message.append(obx).append('\r');
        }
        return message.toString();
    }

    private static String obxComValor16(String valor16) {
        return "OBX|1|ST|545^FICT_CODIGO^99FICT|1|NEWS2" + "|".repeat(11) + valor16;
    }

    private static String mapeamentoComMascaras(String... entradas) {
        StringBuilder yaml = new StringBuilder(MAPEAMENTO_COM_MASCARAS);
        for (String entrada : entradas) {
            yaml.append("          - ").append(entrada).append('\n');
        }
        return yaml.toString();
    }

    private static final String ETIQUETA_8_3 = "{ nome: etiqueta-8-3, formato: \"{matricula:8}{vinculo:3}\" }";
    private static final String COM_PREFIXO = "{ nome: com-prefixo, formato: \"T{matricula:7}\" }";

    private static List<?> sinais(String yaml, String message) {
        Hl7Processor processor = Hl7Handler.builder().withMappingContent(yaml).build();
        return (List<?>) processor.read(message).toMap().get("sinais");
    }

    private static Object profissionalDoPrimeiroSinal(String yaml, String message) {
        return ((Map<?, ?>) sinais(yaml, message).get(0)).get("profissional");
    }

    private static Map<String, Object> resultado(Object matricula, Object vinculo, Object mascara, Object original) {
        Map<String, Object> esperado = new LinkedHashMap<>();
        esperado.put("matricula", matricula);
        esperado.put("vinculo", vinculo);
        esperado.put("mascara", mascara);
        esperado.put("original", original);
        return esperado;
    }

    @Test
    @DisplayName("Deve separar matrícula e vínculo de 8+3 dígitos e guardar o valor com zeros à esquerda em original")
    void shouldSplitEightThreeMaskKeepingOriginal() {
        String message = oru(obxComValor16("00032810009"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3);

        assertThat(profissionalDoPrimeiroSinal(yaml, message))
                .isEqualTo(resultado(32810L, 9L, "etiqueta-8-3", "00032810009"));
    }

    @Test
    @DisplayName("Deve aplicar a máscara 8+3 a um valor sem zeros à esquerda")
    void shouldApplyEightThreeMaskWithoutLeadingZeros() {
        String message = oru(obxComValor16("12345678123"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3);

        assertThat(profissionalDoPrimeiroSinal(yaml, message))
                .isEqualTo(resultado(12345678L, 123L, "etiqueta-8-3", "12345678123"));
    }

    @Test
    @DisplayName("Deve casar a máscara com prefixo literal quando o prefixo é igual")
    void shouldMatchLiteralPrefixMask() {
        String message = oru(obxComValor16("T1234567"));
        String yaml = mapeamentoComMascaras(COM_PREFIXO);

        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(resultadoComPrefixo("T1234567"));
    }

    @Test
    @DisplayName("Não deve casar a máscara com prefixo literal quando o prefixo é diferente")
    void shouldNotMatchLiteralPrefixWithDifferentCharacter() {
        String message = oru(obxComValor16("X1234567"));
        String yaml = mapeamentoComMascaras(COM_PREFIXO);

        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(semCasamento("X1234567"));
    }

    @Test
    @DisplayName("Deve manter letras e zeros de uma parte do tipo texto")
    void shouldKeepLettersAndZerosInTextPart() {
        String message = oru(obxComValor16("0A1B"));
        String yaml = mapeamentoComMascaras("{ nome: codigo-texto, formato: \"{codigo:4:texto}\" }");

        Map<String, Object> esperado = new LinkedHashMap<>();
        esperado.put("codigo", "0A1B");
        esperado.put("mascara", "codigo-texto");
        esperado.put("original", "0A1B");
        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(esperado);
    }

    @Test
    @DisplayName("Deve encaixar cada valor na máscara do seu tamanho quando há máscaras de tamanhos diferentes")
    void shouldMatchEachValueInItsOwnLengthMask() {
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3, COM_PREFIXO);

        assertThat(profissionalDoPrimeiroSinal(yaml, oru(obxComValor16("00032810009"))))
                .isEqualTo(resultado(32810L, 9L, "etiqueta-8-3", "00032810009"));
        assertThat(profissionalDoPrimeiroSinal(yaml, oru(obxComValor16("T1234567"))))
                .isEqualTo(resultadoComPrefixo("T1234567"));
    }

    @Test
    @DisplayName("Não deve casar valor com um dígito a mais na máscara 8+3")
    void shouldNotMatchOneDigitMore() {
        String message = oru(obxComValor16("000328100091"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3);

        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(semCasamento("000328100091"));
    }

    @Test
    @DisplayName("Não deve casar valor com um dígito a menos na máscara 8+3")
    void shouldNotMatchOneDigitLess() {
        String message = oru(obxComValor16("0003281009"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3);

        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(semCasamento("0003281009"));
    }

    @Test
    @DisplayName("Não deve casar letra em parte numérica da máscara")
    void shouldNotMatchLetterInNumericPart() {
        String message = oru(obxComValor16("00032810A09"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3);

        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(semCasamento("00032810A09"));
    }

    @Test
    @DisplayName("Deve devolver mascara nulo e o original quando nenhuma máscara casa, sem lançar exceção")
    void shouldReturnNullMaskWhenNothingMatches() {
        String message = oru(obxComValor16("237273"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3, COM_PREFIXO);

        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(semCasamento("237273"));
    }

    @Test
    @DisplayName("Deve devolver null para campo vazio quando há máscaras")
    void shouldReturnNullForEmptyFieldWithMasks() {
        String message = oru(obxComValor16(""));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3);

        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isNull();
    }

    @Test
    @DisplayName("Deve rejeitar na carga duas máscaras que podem aceitar o mesmo valor")
    void shouldRejectAmbiguousMasks() {
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3, "{ nome: outra, formato: \"{c:9}{d:2}\" }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("Ambiguous masks")
                .hasMessageContaining("sinais.item.profissional");
    }

    @Test
    @DisplayName("Deve aceitar na carga máscaras de mesmo tamanho com literais diferentes")
    void shouldAcceptMasksWithDifferentLiterals() {
        String yaml = mapeamentoComMascaras("{ nome: com-t, formato: \"T{matricula:7}\" }",
                "{ nome: com-x, formato: \"X{matricula:7}\" }");

        assertThatCode(() -> Hl7Handler.builder().withMappingContent(yaml).build()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Deve rejeitar na carga nome de parte reservado")
    void shouldRejectReservedPartName() {
        String yaml = mapeamentoComMascaras("{ nome: reservado, formato: \"{original:3}\" }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("reserved part name 'original'");
    }

    @Test
    @DisplayName("Deve rejeitar na carga parte repetida na mesma máscara")
    void shouldRejectDuplicatePartInSameMask() {
        String yaml = mapeamentoComMascaras("{ nome: repetida, formato: \"{a:3}{a:3}\" }");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("duplicate part 'a'");
    }

    @Test
    @DisplayName("Deve rejeitar na carga lista de máscaras vazia")
    void shouldRejectEmptyMaskList() {
        String yaml = MAPEAMENTO_COM_MASCARAS.replace("mascaras:\n", "mascaras: []\n");

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("'mascaras' must be a non-empty list");
    }

    @Test
    @DisplayName("Deve rejeitar na carga mascaras junto com tipo no mesmo nó")
    void shouldRejectMascarasWithTipo() {
        String yaml = "mappings:\n"
                + "  sinais:\n"
                + "    lista: \"OBX[*]\"\n"
                + "    item:\n"
                + "      profissional:\n"
                + "        hl7: \"16.1\"\n"
                + "        tipo: texto\n"
                + "        mascaras:\n"
                + "          - { nome: etiqueta-8-3, formato: \"{matricula:8}{vinculo:3}\" }\n";

        assertThatThrownBy(() -> Hl7Handler.builder().withMappingContent(yaml).build())
                .isInstanceOf(Hl7MappingException.class)
                .hasMessageContaining("'mascaras' cannot be used with 'tipo'");
    }

    @Test
    @DisplayName("Deve aplicar as máscaras a cada OBX de uma lista, com o OBX-16 de cada item")
    void shouldApplyMasksToEachObxInList() {
        String message = oru(obxComValor16("00032810009"), obxComValor16("T1234567"), obxComValor16("237273"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3, COM_PREFIXO);

        List<?> sinais = sinais(yaml, message);

        assertThat(sinais).hasSize(3);
        assertThat(((Map<?, ?>) sinais.get(0)).get("profissional"))
                .isEqualTo(resultado(32810L, 9L, "etiqueta-8-3", "00032810009"));
        assertThat(((Map<?, ?>) sinais.get(2)).get("profissional")).isEqualTo(semCasamento("237273"));
    }

    @Test
    @DisplayName("Deve fazer bindTo do resultado da máscara para um objeto aninhado do VO")
    void shouldBindMaskResultToNestedVo() {
        String message = oru(obxComValor16("00032810009"));
        String yaml = mapeamentoComMascaras(ETIQUETA_8_3);

        MascarasVO vo = Hl7Handler.builder().withMappingContent(yaml).build()
                .read(message).bindTo(MascarasVO.class);

        assertThat(vo.getSinais()).hasSize(1);
        ProfissionalVO profissional = vo.getSinais().get(0).getProfissional();
        assertThat(profissional.getMatricula()).isEqualTo(32810L);
        assertThat(profissional.getVinculo()).isEqualTo(9L);
        assertThat(profissional.getMascara()).isEqualTo("etiqueta-8-3");
        assertThat(profissional.getOriginal()).isEqualTo("00032810009");
    }

    @Test
    @DisplayName("Deve substituir a lista de máscaras pela sobreposição porVersao")
    void shouldReplaceMaskListWithVersionOverlay() {
        String message = oru(obxComValor16("237273"));
        String yaml = "mappings:\n"
                + "  sinais:\n"
                + "    lista: \"OBX[*]\"\n"
                + "    item:\n"
                + "      profissional:\n"
                + "        hl7: \"16.1\"\n"
                + "        mascaras:\n"
                + "          - { nome: etiqueta-8-3, formato: \"{matricula:8}{vinculo:3}\" }\n"
                + "porVersao:\n"
                + "  \"2.6\":\n"
                + "    sinais:\n"
                + "      item:\n"
                + "        profissional:\n"
                + "          mascaras:\n"
                + "            - { nome: seis-digitos, formato: \"{matricula:6}\" }\n";

        Map<String, Object> esperado = new LinkedHashMap<>();
        esperado.put("matricula", 237273L);
        esperado.put("mascara", "seis-digitos");
        esperado.put("original", "237273");
        assertThat(profissionalDoPrimeiroSinal(yaml, message)).isEqualTo(esperado);
    }

    private static Map<String, Object> semCasamento(String original) {
        Map<String, Object> esperado = new LinkedHashMap<>();
        esperado.put("mascara", null);
        esperado.put("original", original);
        return esperado;
    }

    private static Map<String, Object> resultadoComPrefixo(String original) {
        Map<String, Object> esperado = new LinkedHashMap<>();
        esperado.put("matricula", 1234567L);
        esperado.put("mascara", "com-prefixo");
        esperado.put("original", original);
        return esperado;
    }

    public static class MascarasVO {
        private List<SinalVO> sinais;

        public List<SinalVO> getSinais() {
            return sinais;
        }

        public void setSinais(List<SinalVO> sinais) {
            this.sinais = sinais;
        }
    }

    public static class SinalVO {
        private ProfissionalVO profissional;

        public ProfissionalVO getProfissional() {
            return profissional;
        }

        public void setProfissional(ProfissionalVO profissional) {
            this.profissional = profissional;
        }
    }

    public static class ProfissionalVO {
        private Long matricula;
        private Long vinculo;
        private String mascara;
        private String original;

        public Long getMatricula() {
            return matricula;
        }

        public void setMatricula(Long matricula) {
            this.matricula = matricula;
        }

        public Long getVinculo() {
            return vinculo;
        }

        public void setVinculo(Long vinculo) {
            this.vinculo = vinculo;
        }

        public String getMascara() {
            return mascara;
        }

        public void setMascara(String mascara) {
            this.mascara = mascara;
        }

        public String getOriginal() {
            return original;
        }

        public void setOriginal(String original) {
            this.original = original;
        }
    }
}

# HL7 Handler (`hl7-handler`)

[![CI](https://github.com/tiagoadmstz/hl7-handler/actions/workflows/ci.yml/badge.svg)](https://github.com/tiagoadmstz/hl7-handler/actions/workflows/ci.yml)

Biblioteca Java de alta performance, desacoplada e extensível para **leitura, escrita, detecção de versão e data binding de mensagens HL7 v2**, com suporte a framing de rede MLLP e de-para semântico orientado a **YAML externo**.

---

## 💡 O que é HL7?

**HL7** significa **Health Level Seven** (*Nível de Saúde Sete*).
O número **7** faz alusão direta à **7ª camada do Modelo OSI (a Camada de Aplicação)**, focando na semântica, integridade e padronização dos dados clínicos trocados entre sistemas de saúde (laboratórios, prontuários eletrônicos, farmácias, radiologia e faturamento).

---

## 🚀 Funcionalidades Principais

1. **Detecção Automática de Versão (`MSH-12`)**:
   - Identifica versões como `2.3`, `2.4`, `2.5`, etc. diretamente no cabeçalho antes do parse completo.
2. **Utilitário de Rede / MLLP ByteStream (`network`)**:
   - Lê e grava mensagens em sockets/streams de rede utilizando o protocolo padrão MLLP (`<VT> 0x0B` ... `<FS> 0x1C <CR> 0x0D`).
3. **Mapeamento De-Para Estruturado via YAML Externo**:
   - Traduz campos crípticos do HL7 (ex: `PID.5.1`, `MSH.9.2`) para nomes de negócio semânticos através de um arquivo `.yaml` configurado externamente, gerando JSON limpo.
4. **Data Binding Dinâmico em VO (Value Object / POJO)**:
   - Converte mensagens HL7 diretamente em classes do seu domínio com segurança de tipos.
5. **Arquitetura SOLID**:
   - Extensibilidade total para adicionar novas versões sem alterar as existentes (Open/Closed Principle).
6. **HL7 v3, CDA R2 e C-CDA (`Hl7Handler.v3()`)**:
   - Lê e escreve mensagens v3 e documentos CDA em XML com o mesmo mapeamento YAML por XPath, gera o ACK v3 (`MCCI_IN000002UV01`) e valida contra XSD, só com `javax.xml` e parser seguro.
7. **HL7 FHIR R4 e R5 (`Hl7Handler.fhir()`)**:
   - Lê, mapeia e constrói recursos e Bundles FHIR em JSON sem HAPI FHIR (apenas Jackson e JDK), com conversão de unidades MDC para UCUM e conversão direta de HL7 v2 para FHIR Bundle.
8. **Módulo de Exemplos Isolado**:
   - Exemplos em **Java Puro**, **Spring Boot** e **Quarkus** mantidos em módulo desacoplado do ciclo de build da biblioteca core.

---

## 📦 Qual artefato usar

A biblioteca é publicada em três artefatos com a mesma API (mesmo pacote `io.github.tiagoadmstz.hl7handler`). Cada artefato é um projeto independente, com código e testes próprios, escritos na sintaxe do seu Java mínimo. Uma correção precisa ser aplicada nos três. Use apenas um por projeto:

| Artefato | Java | Jackson |
|---|---|---|
| `hl7-handler-core` | 17 ou superior | 3 (`tools.jackson`) |
| `hl7-handler-java11` | 11 a 16 | 2 (`com.fasterxml.jackson`) |
| `hl7-handler-java8` | 8 | 2 (`com.fasterxml.jackson`) |

```xml
<dependency>
    <groupId>io.github.tiagoadmstz.hl7handler</groupId>
    <artifactId>hl7-handler-core</artifactId>
    <version>0.2.0</version>
</dependency>
```

---

## 📥 Instalação

Os artefatos são publicados no GitHub Packages, que exige autenticação mesmo para leitura. Declare o repositório no `pom.xml` do projeto:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/tiagoadmstz/hl7-handler</url>
        <snapshots>
            <enabled>false</enabled>
        </snapshots>
    </repository>
</repositories>
```

No `~/.m2/settings.xml`, configure o servidor `github` com um **token clássico** (*Personal access token (classic)*) com o escopo `read:packages`. O registro Maven do GitHub Packages não aceita token *fine-grained*. Use uma variável de ambiente em vez de gravar o token no arquivo:

```xml
<servers>
    <server>
        <id>github</id>
        <username>SEU_USUARIO_GITHUB</username>
        <password>${env.GITHUB_PACKAGES_TOKEN}</password>
    </server>
</servers>
```

Se o `settings.xml` tiver um `<mirror>` com `<mirrorOf>*</mirrorOf>` (Nexus, Archiva, Artifactory), acrescente `,!github` ao `mirrorOf`. Sem isso, o pedido ao GitHub Packages é desviado para o mirror.

Adicione o artefato correspondente à versão do Java do projeto (ver a tabela acima):

```xml
<dependency>
    <groupId>io.github.tiagoadmstz.hl7handler</groupId>
    <artifactId>hl7-handler-core</artifactId>
    <version>0.2.0</version>
</dependency>
<dependency>
    <groupId>io.github.tiagoadmstz.hl7handler</groupId>
    <artifactId>hl7-handler-java11</artifactId>
    <version>0.2.0</version>
</dependency>
<dependency>
    <groupId>io.github.tiagoadmstz.hl7handler</groupId>
    <artifactId>hl7-handler-java8</artifactId>
    <version>0.2.0</version>
</dependency>
```

Cada projeto usa apenas um deles.

---

## 🧬 Versões HL7 suportadas

O parser é um só para todas as versões v2 (2.1 a 2.9). A versão lida em `MSH-12` escolhe um perfil em `hl7-handler-core/src/main/resources/hl7/profiles/` (um `.properties` por versão) e a estratégia que define o `MSH-9` do ACK, o uso de `MSH-18`, o 5º caractere de `MSH-2`, o formato de data (TS ou DTM) e as coordenadas padrão do evento e do ID do paciente.

Versão desconhecida nunca bloqueia o parse: a leitura segue com o perfil mais próximo e o aviso aparece em `Hl7Message.warnings()`. As amostras de cada versão ficam em `src/test/resources/samples/versions/` de cada módulo.

| Versão | O que muda | Como a lib trata | Perfil |
|---|---|---|---|
| 2.1 | `MSH-9` só com o tipo; evento no `EVN-1`; sem `MSH-18` | evento lido em `EVN.1`; ACK com `MSH-9` = `ACK`; `MSH-18` não é copiado | 2.1 |
| 2.2 | `MSH-9` = tipo^evento; sem `MSH-18` | evento lido em `MSH.9.2`; ACK com `ACK^evento`; ID do paciente em `PID.2.1` | 2.2 |
| 2.3 | `MSH-18` (charset) disponível; ID do paciente em `PID-2` | charset do `MSH-18` aplicado; ACK com `ACK^evento`; ID em `PID.2.1` | 2.3 |
| 2.3.1 | `MSH-9.3` com a estrutura da mensagem; ID do paciente em `PID-3` | ACK com `ACK^evento^ACK`; ID em `PID.3.1` | 2.3.1 |
| 2.4 | `MSH-9.3` com a estrutura da mensagem | ACK com `ACK^evento^ACK`; ID em `PID.3.1` | 2.4 |
| 2.5 / 2.5.1 | `TS` com fuso horário | `MSH-7` do ACK em TS com offset (`yyyyMMddHHmmssZ`); ACK com `ACK^evento^ACK`; ID em `PID.3.1` | 2.5 / 2.5.1 |
| 2.6 | `DTM` no lugar de `TS` (com microssegundos e fuso); `MSH-18` costuma vir como `UNICODE UTF-8` em monitores multiparamétricos (ex.: gateways de sinais vitais) | `MSH-7` do ACK em DTM; ID em `PID.3.1` | 2.6 |
| 2.7 / 2.7.1 | `MSH-2` com 5º caractere de truncamento (`#`) | o `#` é aceito e repetido no `MSH-2` do ACK | 2.7 / 2.7.1 |
| 2.8 | Mesmas regras de 2.7.1 (DTM e truncamento) | idem; é também o fallback de 2.8.x e 2.9 | 2.8 |
| 2.9 e outras numéricas sem perfil próprio (ex.: 3.0) | não há perfil próprio | texto da versão preservado (`MSH-12`, `Hl7Version`); usa o perfil mais próximo abaixo, 2.8, com aviso | 2.8 |
| Desconhecida (sem `MSH-12` ou valor não numérico) | não se aplica | usa o perfil 2.5 (baseline), com aviso | 2.5 |

---

## 🩺 HL7 v3 e CDA R2

O v3 é outra família, em XML, e por isso tem um leitor próprio: `Hl7Handler.v3()`. Ele lê **mensagens v3** (raiz como `PRPA_IN201301UV02`, com `interactionId`) e **documentos CDA R2** (`ClinicalDocument`). A raiz precisa estar no namespace `urn:hl7-org:v3`.

```java
private static final Hl7V3Processor CDA = Hl7Handler.v3()
    .withMapping(new File("caminho/para/cda-mapeamento.yaml"))
    .build();

Hl7V3Result result = CDA.read(xml);              // ou read(InputStream) / readBytes(byte[])
result.document().format();                      // Hl7V3Format.CDA
result.document().versionIdentifier();           // "CDA-R2"
result.document().get("hl7:title");              // "" quando o caminho não existe
result.document().getAll("hl7:component//hl7:observation/hl7:code/@code");
SumarioVO vo = result.bindTo(SumarioVO.class);
```

- O `Hl7V3Processor` é imutável e thread-safe, como o `Hl7Processor`. O `toMap()` é calculado uma vez, e o `toRawJson()` converte o XML inteiro (atributos como `@nome`, texto como `#text`).
- Cada tipo de documento tem uma estratégia em `v3.version`: `CcdaStrategy`, `CdaR2Strategy` e `Hl7V3MessageStrategy`, consultadas nessa ordem. Ela define o `versionIdentifier`, os avisos (`typeId` diferente de `POCD_HD000040`, mensagem sem `interactionId`, `ITSVersion` diferente de `XML_1.0`) e as coordenadas semânticas.
- Para perfis nacionais ou outros guias, registre a sua estratégia num `Hl7V3StrategyRegistry` e passe-o em `Hl7V3Builder.strategyRegistry(...)`. As estratégias customizadas têm prioridade sobre as embutidas.
- Raiz no namespace v3 sem estratégia correspondente é lida como `MESSAGE`, com aviso em `warnings()`.
- **Segurança:** o parser recusa `DOCTYPE`, entidades externas e `XInclude`, o que evita XXE. XML malformado ou fora do namespace v3 lança `Hl7ParseException`.

### Mapeamento v3 (XPath)

```yaml
formato: CDA                 # opcional: CDA ou MESSAGE
namespaces:                  # opcional: prefixos além de hl7, sdtc e xsi
  ext: "urn:exemplo"
mappings:
  documentoId: "#documentId"
  titulo: "hl7:title"
  paciente:
    cns: "hl7:recordTarget/hl7:patientRole/hl7:id[@root='2.16.840.1.113883.13.236']/@extension"
    nascimento: { xpath: "hl7:recordTarget/hl7:patientRole/hl7:patient/hl7:birthTime/@value", tipo: data }
    sexo: { xpath: "hl7:recordTarget/hl7:patientRole/hl7:patient/hl7:administrativeGenderCode/@code", padrao: "U" }
  origem: { valor: "CDA" }
  exames:
    lista: "hl7:component/hl7:structuredBody/hl7:component/hl7:section//hl7:observation"
    item:
      codigo: "hl7:code/@code"
      valor: { xpath: "hl7:value/@value", tipo: numero }
```

- **Caminhos:** XPath 1.0, relativo à raiz do documento. Dentro de `item`, o caminho é relativo ao nó da lista. O XPath 1.0 não tem namespace padrão, então os elementos v3 sempre levam o prefixo `hl7:`.
- **Diretivas:** as mesmas do v2, com `xpath` (ou `path`) no lugar de `hl7`. São elas `fallback` (outro XPath), `padrao` (valor fixo), `tipo`, `valor` e `lista` + `item`. Os conversores (`texto`, `numero`, `data`, `booleano` e os registrados em `converter(...)`) também são os do v2, e só recebem valores não vazios.
- **Coordenadas semânticas** começam com `#`, sempre a partir da raiz:
  - CDA: `#documentId`, `#patientId`, `#effectiveTime`, `#documentType` e `#title`;
  - mensagem: `#messageId`, `#interactionId`, `#creationTime`, `#patientId` e `#sender`.
- **`namespace(...)` no builder:** se o prefixo também estiver no `namespaces:` do YAML, vale o do builder. `hl7`, `sdtc` e `xsi` não podem ser redefinidos.
- **Validação no `build()`:** XPath que não compila, prefixo não declarado, `tipo` desconhecido, `formato` inválido e `lista` sem `item` lançam `Hl7MappingException` com o caminho do nó. Um `formato` diferente do documento lido falha no `toMap()`.

### C-CDA

Um `ClinicalDocument` com o `templateId` do US Realm Header (`2.16.840.1.113883.10.20.22.1.1`) é lido pela `CcdaStrategy`. O formato continua `CDA`, e o `versionIdentifier` vem da `extension` do header:

| `extension` | `versionIdentifier` |
|---|---|
| `2015-08-01` | `C-CDA-R2.1` |
| `2014-06-09` | `C-CDA-R2.0` |
| ausente | `C-CDA-R1.1` |
| outra | `C-CDA` |

- **Coordenadas:** além das do CDA, há `#documentTemplateId`, `#patientGiven`, `#patientFamily`, `#patientBirthTime`, `#patientGender`, `#authorTime` e `#custodianName`.
- **Avisos:** `code/@codeSystem` diferente de LOINC, `recordTarget` ausente e `languageCode` ausente.

### Escrita v3

O writer faz o caminho inverso da leitura, com o mesmo YAML: cada chave do `Map` (ou do VO) é gravada no XPath da mesma chave do mapeamento.

```java
private static final Hl7V3Writer WRITER = Hl7Handler.v3()
    .withMapping(new File("caminho/para/prpa-escrita.yaml"))
    .template(Path.of("caminho/para/template.xml"))   // opcional
    .buildWriter();

String xml = WRITER.write(Map.of("mensagemId", "MSG-001", "paciente", Map.of("nome", "Maria")));
byte[] utf8 = WRITER.writeBytes(pacienteVO);
```

```yaml
formato: MESSAGE
raiz: PRPA_IN201301UV02          # usada quando não há template
mappings:
  mensagemId: "hl7:id/@extension"
  versao: { xpath: "hl7:versionCode/@code", valor: "V3-2008N" }
  paciente:
    id: "hl7:controlActProcess/hl7:subject/hl7:registrationEvent/hl7:subject1/hl7:patient/hl7:id[@root='2.16.840.1.113883.13.236']/@extension"
    nome: "hl7:controlActProcess/hl7:subject/hl7:registrationEvent/hl7:subject1/hl7:patient/hl7:patientPerson/hl7:name/hl7:given"
    nascimento: { xpath: "hl7:controlActProcess/hl7:subject/hl7:registrationEvent/hl7:subject1/hl7:patient/hl7:patientPerson/hl7:birthTime/@value", tipo: data }
```

- **Raiz:** vem do template, se houver, ou da chave `raiz` (ou `root`). Sem nenhum dos dois, `buildWriter()` falha.
- **Caminhos graváveis:**
  - cada passo é um elemento com predicados opcionais `[@attr='valor']` (o atributo é criado junto) ou `[n]`;
  - o último passo pode ser um `@atributo`, um elemento (recebe o texto) ou `text()`;
  - `//`, `..`, `|`, `*`, eixos e funções são recusados no `buildWriter()`, inclusive numa coordenada `#nome` que não seja gravável, como `#documentId`.
- **Ordem dos elementos:** os elementos novos entram na ordem do YAML. Se o XSD exigir outra ordem, use um template com o esqueleto do documento: o writer preenche os elementos que já existem.
- **Valores:**
  - **Nulo ou ausente:** usa o `padrao`; sem `padrao`, nada é criado. O `fallback` é ignorado na escrita.
  - **Constante:** `valor` com `xpath` é sempre gravado; sem `xpath`, a constante só vale na leitura.
  - **Datas:** `LocalDate`, `LocalDateTime` e `OffsetDateTime`, e também uma string ISO com `tipo: data`, viram TS HL7 (`yyyyMMdd`, `yyyyMMddHHmmss`, `yyyyMMddHHmmss±zzzz`).
  - **Conversores:** os demais conversores não têm caminho inverso, e o valor é gravado como texto.
- **`lista` + `item`:** cria um elemento para cada item da lista, e os caminhos do `item` são relativos a ele.
- **Saída e concorrência:** o XML sai em UTF-8, com declaração, indentado por padrão (`indent(false)` desliga). O `Hl7V3Writer` é imutável e thread-safe.
- **Round-trip:** `Hl7V3Document.toXml()` serializa de volta um documento lido.

### ACK v3

```java
Hl7V3Document mensagem = PROCESSOR.read(xml).document();
String ack = Hl7Handler.generateV3Ack(mensagem);                                   // AA
String erro = Hl7Handler.generateV3Ack(mensagem, Hl7V3AckCode.AE, "Paciente sem CNS");
```

O ACK é um `MCCI_IN000002UV01` com:
- `id` novo e `creationTime` atual;
- `processingCode` copiado da mensagem recebida;
- `sender` e `receiver` invertidos em relação à mensagem recebida;
- `acknowledgement` com o código (`AA`, `AE`, `AR`, `CA`, `CE` ou `CR`) e o `id` da mensagem recebida em `targetMessage`.

Um texto não vazio vira `acknowledgementDetail`. Documento CDA lança `IllegalArgumentException`.

### Validação por XSD

```java
Hl7V3Processor processor = Hl7Handler.v3()
    .schema(Path.of("caminho/para/CDA.xsd"))
    .schemaValidation(Hl7V3SchemaMode.STRICT)   // padrão; WARN só registra avisos
    .build();
```

- **Modos:**
  - **`STRICT`:** um documento fora do XSD lança `Hl7V3SchemaValidationException`, que estende `Hl7ParseException`, com `errors()` (linha, coluna e mensagem).
  - **`WARN`:** os erros vão para `document().warnings()`.
- **Carga do XSD:** o XSD é compilado uma vez no `build()`/`buildWriter()`. O `include`/`import` relativo funciona a partir do disco ou do classpath (`file` e `jar`), sem acesso à rede. O `xsi:schemaLocation` do documento é ignorado.
- **Writer:** com XSD configurado, o `Hl7V3Writer` valida o XML gerado antes de devolvê-lo.
- **XSDs oficiais:** a biblioteca não traz os XSDs da HL7, que têm licença própria. Baixe-os no site da HL7 e aponte o `schema(...)` para eles.

---

## 🔥 HL7 FHIR (R4 e R5)

O suporte a FHIR é obtido através de `Hl7Handler.fhir()`, **sem dependências externas pesadas** (sem HAPI FHIR, utilizando apenas Jackson e a JDK nos três módulos da biblioteca):

```java
// Leitura e consulta direta em recurso FHIR
FhirProcessor fhir = Hl7Handler.fhir().build();
FhirResource resource = fhir.read(json).resource();

resource.resourceType();                      // "Observation"
resource.id();                                // "obs-001"
resource.version();                           // FhirVersion.R4 ou FhirVersion.R5
resource.get("code.coding[0].code");          // "150020"
resource.get("valueQuantity.value");          // "98.0"
List<String> types = resource.getAll("entry[*].resource.resourceType");
```

### Mapeamento YAML para Recursos

```yaml
familia: fhir
recurso: Observation
mappings:
  id: "id"
  status: "status"
  sinalVital: { de: "code.coding[0].display", fallback: "code.text" }
  valor: { de: "valueQuantity.value", tipo: numero }
  unidade: { de: "valueQuantity.unit", padrao: "N/A" }
  origem: { valor: "MONITOR" }
porVersao:
  R5:
    dispositivo: "device.reference.reference"
```

```java
FhirProcessor processor = Hl7Handler.fhir()
    .withMapping(new File("caminho/para/mapeamento.yaml"))
    .build();

Map<String, Object> map = processor.read(json).toMap();
MeuVO vo = processor.read(json).bindTo(MeuVO.class);
```

### Conversão v2 → FHIR Bundle (Monitores e Dispositivos)

A biblioteca converte mensagens HL7 v2 (como `ORU^R01` de monitores multiparamétricos) diretamente em um `Bundle` FHIR (`transaction` ou `collection`), gerando as entidades de `Patient`, `Device` (com identificador EUI-64) e todas as `Observation` com códigos IEEE 11073-10101 (MDC) e unidades fisiológicas convertidas para UCUM via `FhirUnits`:

```java
FhirResource bundle = Hl7Handler.fhir()
    .withMapping(new File("mindray-oru-r01-to-fhir.yaml"))
    .convert(rawHl7); // ou convert(hl7Message)

bundle.isBundle();                            // true
bundle.get("type");                           // "transaction"
String jsonBundle = bundle.toPrettyJson();
```

Regras de conversão:

- **Paciente (`PID`)**: identificador com valor (`PID-3.1`), tipo (`PID-3.5`) e emissor (`PID-3.4`); nome com família (`PID-5.1`), nome (`PID-5.2`) e nome do meio (`PID-5.3`); `birthDate` a partir de `PID-7` (AAAAMMDD, omitido se inválido); `gender` a partir de `PID-8` (`M`, `F`, `O`, `U`).
- **Valor (`OBX-2`)**: `NM` e `SN` viram `valueQuantity` (texto não numérico vira `valueString`); `CNE`, `CWE`, `CE` e `CF` viram `valueCodeableConcept`; `ST`, `TX` e `FT` viram `valueString`, com `\X0A\` convertido em quebra de linha.
- **Unidade (`OBX-6`)**: componentes MDC convertidos para UCUM (ex.: `mm[Hg]`, `/min`, `%`, `1`); unidade desconhecida fica como texto, sem `system` nem `code`.
- **Sistema de código (`OBX-3.3` e `OBX-5.3`)**: `MDC` vira IEEE 11073-10101, `LN` vira LOINC, `SCT`/`SNM` vira SNOMED CT e `UCUM` vira UCUM; nomes privados (ex.: `99FICT`, `L`) são omitidos, mantendo `code` e `display`.

### Montagem de recursos e Bundles (saída)

Na saída (`buildWriter().write(...)`), a `montagem` gera um recurso ou um Bundle a partir de um `Map` ou de um VO:

- **Regra simples**: `"$.chave"` lê a raiz do dado; `"$.a.b.c"` e `"$.lista[0].x"` leem caminhos aninhados e índices de listas; `"@.a.b"` lê o item atual de uma lista (só dentro de `lista`); um literal ou `{ valor: ... }` grava o valor fixo. `{ de: ..., fallback: ..., padrao: ..., tipo: ... }` continua valendo. Caminho ausente vira `null`, e o elemento não é gravado.
- **Bloco de elementos**: quando a chave de `montagem` tem uma **lista YAML**, cada elemento da lista é um bloco que gera 0 a N elementos, acrescentados na ordem ao array FHIR daquela chave:
  - `item`: mapa de regras relativo ao elemento gerado (obrigatório);
  - `lista` (alias `list`): um elemento por item da lista apontada por `$.x`; lista vazia ou ausente não gera nada;
  - `se` (alias `if`): gera o bloco só se o caminho existir e não for vazio (`null`, texto vazio, lista ou mapa vazio). Dentro de `lista` pode usar `@.`, avaliado por item;
  - um elemento sem nenhum valor preenchido não é adicionado.
- **Referências (`urn`)**: `{ urn: nome }` devolve `urn:uuid:<id>`, o mesmo id para o mesmo nome em toda a gravação; `{ urn: "@nome" }` tem um id por item da lista. Os ids são criados na primeira utilização, então uma referência pode aparecer antes do bloco que a declara.

```yaml
familia: fhir
recurso: Bundle
montagem:
  type: { valor: transaction }
  entry:
    - item:                                   # bloco único
        fullUrl: { urn: paciente }
        resource.resourceType: { valor: Patient }
        resource.identifier[0].value: "$.paciente.prontuario"
    - lista: "$.sinais"                       # um elemento por sinal
      item:
        fullUrl: { urn: "@sinal" }
        resource.resourceType: { valor: Observation }
        resource.code.coding[0].code: "@.codigo"
        resource.valueQuantity.value: { de: "@.valor", tipo: numero }
        resource.subject.reference: { urn: paciente }
    - se: "$.equipamento.id"                  # bloco opcional
      item:
        fullUrl: { urn: equipamento }
        resource.resourceType: { valor: Device }
        resource.identifier[0].value: "$.equipamento.id"
```

```java
AtomicInteger sequencia = new AtomicInteger();
FhirWriter writer = Hl7Handler.fhir()
    .withMapping(yaml)
    .idGenerator(() -> "id-" + sequencia.incrementAndGet()) // padrão: UUID aleatório
    .buildWriter();

String bundle = writer.write(dados); // Map ou VO
```

O mapeamento é validado no carregamento (`buildWriter()`), e erro de carga é lançado como `Hl7MappingException` com o caminho YAML, por exemplo `montagem.entry[1]`. São erros: bloco sem `item`; `item` que não é mapa; `lista` ou `se` com caminho que não começa por `$.` (ou `@.` no `se`); chave desconhecida no bloco (válidas: `item`, `lista`, `list`, `se`, `if`); `@.` ou `urn: "@..."` fora de `lista`; `urn` vazio; lista de blocos aninhada dentro de `item`. Montagens planas que já existiam continuam carregando sem mudança.

---

## 📦 Estrutura do Repositório

```
hl7-handler/
├── pom.xml                                  <- POM raiz (multi-módulo, toolchains)
├── hl7-handler-core/                        <- Artefato Java 17+ (Jackson 3, module-info)
│   ├── src/main/java/io/github/tiagoadmstz/hl7handler/
│   │   ├── Hl7Handler.java                  <- Fachada fluente pública
│   │   ├── api/                             <- Interfaces públicas (Hl7Reader, etc.)
│   │   ├── binding/                         <- Jackson JSON & Data Binding em VOs
│   │   ├── mapping/                         <- De-Para via YAML (YamlLoader, Transformer)
│   │   ├── model/                           <- Hl7Message, Hl7Segment, Hl7Field, etc.
│   │   ├── network/                         <- MllpStreamReader (Stream / ByteStream)
│   │   ├── parser/                          <- Parsers e detecção de versão
│   │   ├── v3/                              <- Leitor HL7 v3 e CDA R2 (parser XML, strategies, mapeamento XPath)
│   │   ├── version/                         <- Strategies por versão v2
│   │   └── writer/                          <- Serializador HL7 v2
│   └── src/test/resources/
│       ├── samples/versions/                <- Uma mensagem por versão HL7 (2.1 a 2.9) e casos de borda
│       ├── samples/v3/                      <- Mensagens v3 e documentos CDA R2
│       └── mappings/                        <- Exemplos de De-Para YAML
├── hl7-handler-java11/                      <- Artefato Java 11 a 16 (Jackson 2, module-info), mesma estrutura
├── hl7-handler-java8/                       <- Artefato Java 8 (Jackson 2, Automatic-Module-Name), mesma estrutura
└── hl7-handler-examples/                    <- Módulo ignorado no build padrão (-Pexamples)
    ├── example-stub/                        <- Stubs, Mocks, VOs compartilhados e MockMllpServer
    ├── example-pure-java/                   <- Exemplo executável em Java puro
    ├── example-pure-java8/                  <- Exemplo em Java 8 (hl7-handler-java8)
    ├── example-spring/                      <- Exemplo API REST com Spring Boot
    └── example-quarkus/                     <- Exemplo API REST com Quarkus
```

---

## 🛠️ Como Compilar

O projeto inclui o **Maven Wrapper** (`mvnw` / `mvnw.cmd`), garantindo que não seja necessária a instalação prévia do Maven.

### Pré-requisito: Maven Toolchains

O build compila com o JDK 25 e roda os testes de cada artefato na JVM do seu Java mínimo (`core` em 17 e 25, `java11` em 11, `java8` em 8). Os JDKs são localizados pelo `~/.m2/toolchains.xml`, independentemente do `JAVA_HOME`:

```xml
<toolchains>
    <toolchain>
        <type>jdk</type>
        <provides><version>8</version></provides>
        <configuration><jdkHome>/caminho/para/jdk-8</jdkHome></configuration>
    </toolchain>
    <!-- repetir para as versões 11, 17 e 25 -->
</toolchains>
```

O Maven pode rodar em Java 8 para os três artefatos. Os exemplos (Spring Boot 4 e Quarkus 3.40) exigem que o próprio Maven rode em Java 17 ou superior.

### Build Padrão (os três artefatos)
```bash
# Windows
.\mvnw.cmd clean test

# Linux / macOS
./mvnw clean test
```

### Build incluindo os Exemplos (Java puro, Spring Boot e Quarkus)
```bash
# Windows
.\mvnw.cmd clean install -Pexamples

# Linux / macOS
./mvnw clean install -Pexamples
```

---

## 🚀 Como Executar os Exemplos

Os módulos de demonstração consomem o módulo compartilhado [`example-stub`](file:///C:/Users/fastw/DEV/hl7-handler/hl7-handler-examples/example-stub) e podem ser iniciados via Maven Wrapper:

### 1. Exemplo Java Puro (Console / Socket TCP MLLP)
Executa a demonstração em console, realizando parse, binding e comunicação via socket real com o `MockMllpServer`:
```bash
# Windows
.\mvnw.cmd exec:java -pl hl7-handler-examples/example-pure-java -D"exec.mainClass=io.github.tiagoadmstz.hl7handler.example.pure.PureJavaExample" -Pexamples

# Linux / macOS
./mvnw exec:java -pl hl7-handler-examples/example-pure-java -Dexec.mainClass="io.github.tiagoadmstz.hl7handler.example.pure.PureJavaExample" -Pexamples
```

Além do parse, do binding e do ACK pelo socket, a demonstração roda três casos:

1. **Laboratório**: ORU_R01 2.5 com seis OBX, lidos em uma lista com `lista: "OBX[*]"`, cada item com código, descrição, valor numérico, unidade e referência.
2. **Monitor 2.6**: sinais vitais com `MSH-18` `UNICODE UTF-8`, `MSH-3` com componentes e timestamps DTM. O exemplo gera o ACK e mostra `MSA-1`, `MSH-9` e `MSA-2`.
3. **Legado 2.3**: ADT_A01 com o ID do paciente em `PID-2`. O mapeamento usa `porVersao: "<2.3.1"` para ler `PID.2.1`; o mesmo arquivo é aplicado a um 2.5 e lê `PID.3.1`.

---

### 2. Exemplo Spring Boot (API REST)
Inicia o servidor Spring Boot na porta `8080`:
```bash
# Windows
.\mvnw.cmd spring-boot:run -pl hl7-handler-examples/example-spring -Pexamples

# Linux / macOS
./mvnw spring-boot:run -pl hl7-handler-examples/example-spring -Pexamples
```

* **Swagger UI**: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)
* **Endpoints disponíveis**:
  * `GET http://localhost:8080/api/hl7/sample-patient` — Retorna o JSON semântico traduzido do paciente (`ADT_A01`).
  * `GET http://localhost:8080/api/hl7/sample-lab` — Retorna o JSON semântico do laudo laboratorial (`ORU_R01`).
  * `POST http://localhost:8080/api/hl7/patient-vo` — Recebe texto bruto HL7 (`text/plain`) e devolve o `PacienteVO` tipado.
  * `POST http://localhost:8080/api/hl7/ack` — Recebe texto bruto HL7 (`text/plain`) e devolve o ACK em `text/plain`.

#### Exemplo de ACK

Salve a mensagem em `mensagem.hl7` (um segmento por linha) e envie:

```bash
curl -X POST http://localhost:8080/api/hl7/ack \
  -H "Content-Type: text/plain" \
  --data-binary @mensagem.hl7
```

```
MSH|^~\&|APP_ORIGEM|HOSP_FICT|APP_DESTINO|HOSP_FICT|20261117090000||ADT^A01|MSG-FICT-1|P|2.5
PID|1||555010^^^HOSP_FICT^MR||PACIENTE^FICTICIO
```

No ACK devolvido, `MSA-1` é `AA`, `MSA-2` é `MSG-FICT-1`, e `MSH-3`/`MSH-4` são os `MSH-5`/`MSH-6` da mensagem enviada (`APP_DESTINO` e `HOSP_FICT`).

---

### 3. Exemplo Quarkus (API REST)
Inicia o Quarkus em modo desenvolvimento (Live Coding) na porta `8080`:
```bash
# Windows
.\mvnw.cmd quarkus:dev -pl hl7-handler-examples/example-quarkus -Pexamples

# Linux / macOS
./mvnw quarkus:dev -pl hl7-handler-examples/example-quarkus -Pexamples
```

* **Swagger UI**: [http://localhost:8080/q/swagger-ui](http://localhost:8080/q/swagger-ui)
* **Quarkus Dev UI**: [http://localhost:8080/q/dev](http://localhost:8080/q/dev)
* **Endpoints disponíveis**:
  * `GET http://localhost:8080/api/hl7/sample-patient`
  * `GET http://localhost:8080/api/hl7/sample-lab`
  * `POST http://localhost:8080/api/hl7/patient-vo`
  * `POST http://localhost:8080/api/hl7/ack` — Recebe texto bruto HL7 (`text/plain`) e devolve o ACK em `text/plain`.

---

### 4. Exemplo Java 8 (executado em JDK 8)
Usa o artefato `hl7-handler-java8` (Java 8, Jackson 2) e roda os mesmos três casos do exemplo Java puro. O código é Java 8: sem `var`, sem `List.of` e com imports explícitos. O módulo não depende do `example-stub`, porque o stub é compilado em Java 25; por isso as amostras e os mapeamentos ficam em `src/main/resources`.

O Maven monta o classpath (em Java 17 ou superior) e a execução usa um JDK 8 apontado em `JAVA8_HOME`:

```powershell
# Windows (PowerShell)
.\mvnw.cmd install -Pexamples -pl hl7-handler-examples/example-pure-java8 -am
.\mvnw.cmd dependency:build-classpath -pl hl7-handler-examples/example-pure-java8 -Dmdep.outputFile=target/classpath.txt -Pexamples
$cp = Get-Content hl7-handler-examples\example-pure-java8\target\classpath.txt
& "$env:JAVA8_HOME\bin\java" -cp "hl7-handler-examples\example-pure-java8\target\classes;$cp" io.github.tiagoadmstz.hl7handler.example.java8.PureJava8Example
```

```bash
# Linux / macOS
./mvnw install -Pexamples -pl hl7-handler-examples/example-pure-java8 -am
./mvnw dependency:build-classpath -pl hl7-handler-examples/example-pure-java8 -Dmdep.outputFile=target/classpath.txt -Pexamples
CP=$(cat hl7-handler-examples/example-pure-java8/target/classpath.txt)
"$JAVA8_HOME/bin/java" -cp "hl7-handler-examples/example-pure-java8/target/classes:$CP" io.github.tiagoadmstz.hl7handler.example.java8.PureJava8Example
```

---

## ⚡ Desempenho

O parser separa linhas, segmentos, repetições, componentes e subcomponentes por varredura de caracteres (`indexOf`), sem `String.split` com regex. Medição com JMH no módulo `hl7-handler-benchmarks`, tempo médio por operação (menor é melhor):

| Benchmark | Baseline (regex split) | Após (varredura) | Ganho |
|---|---|---|---|
| `parseAdtV25` | 24,70 µs ± 1,34 | 9,49 µs ± 3,03 | 61,6% |
| `parseMonitorOruV26` | 34,44 µs ± 0,97 | 9,45 µs ± 3,70 | 72,5% |
| `parseOruWith200Obx` | 1.275,92 µs ± 674,02 | 340,14 µs ± 47,02 | 73,3% |
| `mapPaciente` | 35,06 µs ± 35,80 | 16,25 µs ± 14,34 | 53,7% |

Ambiente: OpenJDK 25.0.1 (Temurin), AMD Ryzen 5 5625U (6 núcleos / 12 threads), Windows 11 Home. JMH 1.37 com `AverageTime`, microssegundos, 1 fork, 3 aquecimentos de 1 s e 5 medições de 1 s; `±` é o intervalo de confiança de 99,9% do JMH. Baseline e após foram medidos em execuções separadas na mesma máquina, então a variância é maior nos casos com erro alto. Comandos completos em [`hl7-handler-benchmarks/README.md`](hl7-handler-benchmarks/README.md).

## 💻 Exemplos de Uso no Código

### 1. Detecção Automática e Extração de Coordenadas
```java
String rawHl7 = "MSH|^~\\&|LAB|HOSP|||20261109||ADT^A01|MSG001|P|2.5\rPID|1||12345||SILVA^JOAO\r";

// Detectar versão
Hl7Version version = Hl7Handler.detectVersion(rawHl7); // Hl7Version.V2_5

// Navegar por coordenadas Segmento.Campo.Componente
Hl7Message message = Hl7Handler.reader().from(rawHl7).toMessage();
String sobrenome = message.get("PID.5.1"); // SILVA
String nome = message.get("PID.5.2");      // JOAO
```

---

### 2. Mapeamento De-Para via Arquivo YAML Externo
Defina seu arquivo `meu-mapeamento.yaml`:
```yaml
version: "2.5"
mappings:
  mensagemId: "MSH.10"
  tipo: "MSH.9.1"
  paciente:
    prontuario: "PID.3.1"
    nome: "PID.5.2"
    sobrenome: "PID.5.1"
```

E no seu código Java:
```java
// Gerar JSON semântico traduzido
String json = Hl7Handler.reader()
    .from(rawHl7)
    .withMapping(new File("caminho/para/meu-mapeamento.yaml"))
    .toJson();
```

#### Diretivas do mapeamento

Além da coordenada em texto (`"PID.5.1"`), um nó pode ser uma diretiva:

```yaml
mappings:
  nascimento: { hl7: "PID.7", tipo: data }
  convenio: { hl7: "IN1.4", fallback: "PV1.20", padrao: "PARTICULAR" }
  origem: { valor: "LAB" }
  resultados:
    lista: "OBX[*]"
    item:
      codigo: "3.1"
      valor: "5"
porVersao:
  "<2.3.1":
    paciente:
      prontuario: "PID.2.1"
```

- Coordenada: `hl7` / `path` / `campo`, com `fallback` / `padrao` e `tipo` / `type` opcionais.
- Constante: `valor` / `value`, com `tipo` opcional.
- Lista: `lista` / `list` (`SEG[*]` ou `SEG.n[*]`), com `item`.
- Um mapa só é lido como diretiva quando **todas** as suas chaves são da diretiva. Um grupo com outras chaves, como `exame: { valor: "OBX.5", unidade: "OBX.6" }`, continua sendo um grupo comum.
- Tipos embutidos: `texto`, `numero`, `data`, `booleano` (e os nomes em inglês).

##### Máscaras de entrada (`mascaras`)

Um campo pode trazer um código composto, como a matrícula seguida do vínculo (`00032810009`). A diretiva `mascaras` (ou `masks`) separa esse valor em partes:

```yaml
profissional:
  hl7: "16.1"
  mascaras:                                                       # ou masks
    - { nome: etiqueta-8-3, formato: "{matricula:8}{vinculo:3}" }   # ou name / format
    - { nome: com-prefixo, formato: "T{matricula:7}" }
```

| Elemento do formato | Significado | Saída |
|---|---|---|
| `{parte:N}` | exatamente N dígitos (N de 1 a 18) | `Long` (zeros à esquerda somem) |
| `{parte:N:texto}` (ou `text`) | exatamente N letras ou dígitos ([A-Za-z0-9]) | `String`, sem alteração |
| qualquer outro caractere | literal, tem de ser igual ao recebido | não gera parte |

Os nomes das partes seguem `[A-Za-z_][A-Za-z0-9_-]*`. O resultado é um mapa com as partes na ordem do formato, depois `mascara` e `original`:

```
00032810009  ->  {matricula=32810, vinculo=9, mascara="etiqueta-8-3", original="00032810009"}
237273       ->  {mascara=null, original="237273"}     (nenhuma máscara casou)
```

- **Valor inteiro:** a máscara casa com o valor todo, nunca com um pedaço dele.
- **Ambiguidade é erro de carga:** duas máscaras do mesmo nó que podem aceitar o mesmo valor (mesmo tamanho e cada posição compatível) são rejeitadas. `{a:8}{b:3}` e `{c:9}{d:2}` são ambíguas; `T{m:7}` e `X{m:7}` não são.
- **Sem casamento não lança exceção:** `mascara` vem `null` e `original` traz o valor recebido.
- **Campo vazio:** segue o tratamento comum, `null` (ou `""` com `keepEmptyStrings`).
- **Nomes reservados:** `mascara` e `original` não podem ser nome de parte.
- **Combinações:** `mascaras` não combina com `tipo`/`type`, `tipoPor`/`typeBy`, `tipos`/`types` nem `unidadePor`/`unitBy` no mesmo nó. Combina com `fallback`/`padrao`, que é resolvido antes.
- **`porVersao`:** uma sobreposição que define `mascaras` substitui a lista inteira.
- **Erros de carga** (`Hl7MappingException` com o caminho YAML): lista vazia ou que não é lista, entrada sem `nome`/`formato`, chave desconhecida, nome de máscara repetido, parte repetida, tamanho fora de 1 a 18, `{` sem fechar, `}` solto, `{...}` malformado e formato sem nenhuma parte.

##### Filtro e prioridade em listas (`onde`, `exceto`, `unicoPor`, `preferir`)

Em uma lista (`lista` + `item`), as diretivas abaixo escolhem quais itens entram no resultado. Em mensagens de alguns monitores multiparamétricos o mesmo sinal aparece em mais de um bloco do OBX-4 (ex.: frequência cardíaca no `1.3.1` e de novo no `1.33.1`); `unicoPor` com `preferir` deixa um só, o do bloco de maior prioridade.

```yaml
sinais:
  lista: "OBX[*]"
  exceto: { "4": "1.33.*" }           # alias except
  unicoPor: "3.1"                     # alias uniqueBy
  preferir:                           # alias prefer
    "4": ["1.1.*", "1.2.*", "1.3.*", "1.43.*"]
  item: { codigo: "3.1", valor: "5" }
escore:
  lista: "OBX[*]"
  onde: { "4": "1.33.*" }             # alias where
  item: { codigo: "3.1", valor: "5" }
```

- **Coordenadas relativas:** as chaves de `onde`/`exceto` e os valores de `unicoPor`/`preferir` são resolvidos como as coordenadas do `item` (ex.: `"4"`, `"3.1"`).
- **Padrão:** `*` casa qualquer sequência (inclusive vazia); os demais caracteres são literais e o valor inteiro tem de casar. Lista de padrões é OU; várias coordenadas no mesmo mapa são E. Valor ausente conta como vazio.
- **`onde`** mantém os itens que casam; **`exceto`** descarta os que casam. Podem vir juntos.
- **`unicoPor`** agrupa os itens com a mesma chave em um só. Item com chave vazia nunca é descartado.
- **`preferir`** exige `unicoPor` e um único campo. Entre os itens de mesma chave vence o que casa com o padrão que vem primeiro na lista; quem não casa com nenhum fica por último; empate fica o primeiro da mensagem. Sem `preferir`, vence o primeiro da mensagem.
- **Ordem:** o resultado segue a posição original de cada item que sobrou. O `item` só é avaliado nos itens mantidos.
- **Repetições de campo:** funciona também com `PID.13[*]`.
- **`porVersao`:** a sobreposição mescla os mapas por chave, como nas demais diretivas, então um `exceto` de `porVersao` acrescenta ou troca só as coordenadas que ele define.
- **Erros de carga** (`Hl7MappingException` com o caminho YAML): condição que não é mapa ou vazia, padrão vazio ou que não é texto, coordenada inválida, `preferir` sem `unicoPor`, `preferir` com zero ou mais de uma coordenada, e chave usada junto com o alias (`onde` e `where`).

##### Tipo pelo OBX-2 e temperatura

Um OBX pode trazer valor numérico (`NM`), codificado (`CNE`, `CWE`) ou texto (`ST`). Com `tipo: numero` fixo, um único valor que não é número derruba o `toMap()`. O `tipoPor` escolhe a conversão pelo campo de tipo do próprio item:

```yaml
temperatura: celsius                  # opcional: converte °F em °C (ou fahrenheit para o contrário)
mappings:
  sinais:
    lista: "OBX[*]"
    item:
      codigo: "3.1"
      tipoValor: "2"
      valor: { hl7: "5", tipoPor: "2", unidadePor: "6" }
      unidade: { hl7: "6.2", ajustarUnidade: true }
```

- **`tipoPor` (`typeBy`):** coordenada do tipo do valor, relativa ao item. No OBX é o OBX-2; o OBX-1 é só a sequência.
  - Tabela padrão: `NM` vira `numero`; `DT`, `DTM` e `TS` viram `data`; os demais tipos, como `CNE`, `CWE`, `ST` e `SN`, ficam como texto.
  - Um `NM` que não é número continua lançando `Hl7MappingException`.
- **`tipos` (`types`):** muda ou amplia a tabela, por exemplo `tipos: { SN: texto, CWE: maiusculo }`. Aceita os conversores embutidos e os registrados em `converter(...)`. Exige `tipoPor` e não pode ser usado junto com `tipo`.
- **Temperatura:**
  - **Como ligar:** `temperatura` (`temperature`) no topo do YAML ou `Hl7Handler.builder().temperatureUnit(Hl7TemperatureUnit.CELSIUS)`. Se os dois existirem, vale o builder. Sem nenhum dos dois, nada é convertido.
  - **Valor:** um valor numérico com `unidadePor` (`unitBy`) é convertido quando a unidade lida é de temperatura e diferente da escolhida.
  - **Arredondamento:** HALF_UP, com as casas decimais do valor original e no mínimo uma (99.0 °F vira 37.2 °C).
  - **Unidade:** `ajustarUnidade: true` (`adjustUnit`) troca o nome da unidade pelo da unidade escolhida, na mesma notação.

  | Unidade | Código MDC | Nome MDC | UCUM | Símbolo |
  |---|---|---|---|---|
  | Celsius | `268192` | `MDC_DIM_DEGC` | `Cel` | `°C` |
  | Fahrenheit | `266560` | `MDC_DIM_FAHR` | `[degF]` | `°F` |

  Outras unidades e valores que não são número ficam como estão.

##### Metadados e faixas de versão

- `version` e `description`: metadados informativos, ignorados na transformação.
- `temperatura` (ou `temperature`): unidade de temperatura (`celsius` ou `fahrenheit`) usada pela conversão descrita acima. Um valor inválido falha no carregamento. Um mapa ou uma coordenada HL7 com esse nome continua sendo campo do template.
- `mappings`: envoltório opcional do template. Se existir como mapa, só ele é transformado; sem ele, todas as chaves que não são metadados formam o template.
- `versoes` (ou `versions`): faixas de versão aceitas pelo arquivo. Se a versão da mensagem não satisfizer a faixa, `toMap` e `bindTo` lançam `Hl7MappingException`. É o único ponto em que a versão bloqueia a leitura, inclusive para versão desconhecida.
- `porVersao` (ou `byVersion`): sobreposições por faixa. Cada chave é uma faixa e o valor é um trecho do mapeamento, mesclado no template base. Se mais de uma faixa casar, a mais específica é aplicada por último e vence: versão exata, depois intervalo fechado (`>=2.3, <2.7`), depois faixa aberta (`>=2.3`), depois curinga (`2.x`, `*`).

Expressões aceitas em `versoes` e nas chaves de `porVersao` (operadores `=`, `==`, `!=`, `>`, `>=`, `<`, `<=`; a vírgula funciona como E):

| Expressão | Significa |
|---|---|
| `"2.5"` | somente 2.5 (não inclui 2.5.1) |
| `">=2.3"` | 2.3 e superiores |
| `"<2.3.1"` | anteriores a 2.3.1 (inclui 2.3) |
| `">=2.3, <2.7"` | de 2.3 até antes de 2.7 |
| `"2.x"` | qualquer 2.x |
| `"*"` | qualquer versão conhecida |

```yaml
versoes: ">=2.3, <2.9"
mappings:
  paciente:
    prontuario: "PID.3.1"
porVersao:
  "<2.3.1":
    paciente:
      prontuario: "PID.2.1"
```

##### Coordenadas e listas

- `SEG.campo.componente.subcomponente`, como `PID.5.1`. O hífen também vale (`PID-5.1`).
- `SEG[n].campo` escolhe a n-ésima ocorrência do segmento (`OBX[2].5`); `CAMPO[n]` escolhe a n-ésima repetição do campo (`PID.3[2].1`).
- `@event` (ou `EVENT`) lê o evento: `MSH-9.2` a partir de 2.2 e `EVN-1` em 2.1. `@patientId` (ou `PATIENT_ID`) lê o ID do paciente da versão: `PID-2.1` até 2.3 e `PID-3.1` a partir de 2.3.1.
- `lista: "OBX[*]"` percorre todas as ocorrências do segmento; `lista: "PID.13[*]"` percorre todas as repetições do campo.
- Dentro de `item`, a coordenada é relativa ao elemento da lista. Em lista de segmento, `"3.1"` é o campo 3, componente 1 do próprio segmento. Em lista de repetição de campo, `"1"` é o componente da repetição; a forma absoluta (`PID.13[*].1`) também funciona. Fora de `item`, coordenada relativa é rejeitada na validação.

#### Validação no carregamento

Todo `withMapping(...)` valida o YAML e lança `Hl7MappingException` com o caminho do erro, por exemplo `Invalid HL7 coordinate 'PID.x' at 'paciente.nome'`. São verificadas chaves duplicadas, coordenadas, listas, tipos e faixas de `versoes` e `porVersao`.

#### Opções do Builder

```java
Hl7Processor processor = Hl7Handler.builder()
    .keepEmptyStrings(true)
    .converter("maiusculo", valor -> valor == null ? null : valor.toUpperCase())
    .temperatureUnit(Hl7TemperatureUnit.CELSIUS)   // opcional; vence o `temperatura` do YAML
    .withMapping(new File("caminho/para/meu-mapeamento.yaml"))
    .build();

PacienteVO vo = processor.read(rawHl7).bindTo(PacienteVO.class);
```

---

### 3. Data Binding Direto para Value Object (VO)
```java
public class PacienteVO {
    private String mensagemId;
    private String tipo;
    private PacienteInfo paciente;
    // getters e setters...
}

PacienteVO vo = Hl7Handler.reader()
    .from(rawHl7)
    .withMapping(new File("caminho/para/meu-mapeamento.yaml"))
    .bindTo(PacienteVO.class);
```

---

### 4. Leitura Direta de Rede / Protocolo MLLP
```java
// Lendo de um socket de rede TCP/IP
try (InputStream in = socket.getInputStream()) {
    Hl7Message message = Hl7Handler.reader()
        .fromMllp(in)
        .toMessage();
}

// Empacotando resposta ACK em MLLP para enviar de volta pela rede:
byte[] ackMllpBytes = Hl7Handler.network().wrap("MSH|^~\\&|...|ACK^A01|...");
```

- `wrap` codifica a mensagem com o charset do MSH-18 (UTF-8 quando ausente). MLLP sobre UTF-16 não é suportado.
- Para ler várias mensagens chamando `readMessage` em sequência, passe um `PushbackInputStream` (ou um stream com `mark`) ou use `readAll`. Num stream comum, um quadro sem o `<CR>` final lança `MllpFramingException` em vez de perder bytes.

---

### ACK

`Hl7Handler.generateAck(mensagem)` gera um ACK `AA` com o texto `Message accepted`. `Hl7Handler.generateAck(mensagem, "AE", "texto")` escolhe o código e o texto. O código é gravado como informado: a biblioteca não o valida, mas o uso padrão é `AA` (aceita), `AE` (erro de aplicação) e `AR` (rejeitada).

```java
Hl7Message mensagem = Hl7Handler.reader().from(rawHl7).toMessage();

String ack = Hl7Handler.generateAck(mensagem);
String erro = Hl7Handler.generateAck(mensagem, "AE", "Paciente não encontrado");
```

Regras do ACK:

- `MSH-3`/`MSH-4` do ACK saem de `MSH-5`/`MSH-6` da mensagem recebida, e `MSH-5`/`MSH-6` do ACK saem de `MSH-3`/`MSH-4`. Os valores são copiados crus, com os componentes. Se a mensagem não trouxe `MSH-5`/`MSH-6`, o ACK usa `HL7_HANDLER` e `LOCAL`.
- `MSH-9` segue a versão: `ACK` (2.1), `ACK^evento` (2.2 e 2.3) e `ACK^evento^ACK` (2.3.1 em diante). Sem evento, usa `R01`.
- `MSH-10` do ACK é `ACK-` seguido do `MSH-10` recebido. Sem `MSH-10`, usa `ACK-` com o instante em segundos.
- `MSA-1` é o código; `MSA-2` é o `MSH-10` recebido, cru; `MSA-3` é o texto com escape HL7 (`|` vira `\F\`, `^` vira `\S\`, `~` vira `\R\`, `&` vira `\T\`, `\` vira `\E\` e quebra de linha vira `\.br\`).
- `MSH-12` é copiado cru. `MSH-7` segue o formato TS ou DTM da versão. `MSH-18` é copiado quando a versão o suporta (2.3 em diante) e a mensagem o trouxe.

### Charset (MSH-18)

| Valor do MSH-18 | Charset Java |
|---|---|
| `ASCII` | `US-ASCII` |
| `8859/1` ou `ISO-8859-1` | `ISO-8859-1` |
| `8859/2` ou `ISO-8859-2` | `ISO-8859-2` |
| `8859/15` ou `ISO-8859-15` | `ISO-8859-15` |
| `UNICODE`, `UNICODE UTF-8` ou `UTF-8` | `UTF-8` |
| `UNICODE UTF-16` ou `UTF-16` | `UTF-16` |
| Outro nome | `Charset.forName` com o próprio valor; se o nome não existir, o charset padrão da leitura |
| Ausente ou em branco | `UTF-8` |

Onde o charset é usado:

- Leitura MLLP (`readMessage`, `readAll`, `readMllp`): o charset é detectado dos bytes do próprio quadro, pelo `MSH-18`, antes de decodificar. Quadro sem `MSH-18` usa o charset do leitor, que é UTF-8 por padrão e muda com `Hl7Handler.network(charset)` ou `Hl7Handler.builder().charset(...)`.
- Parser: as sequências `\Xhh\` são decodificadas com o charset da mensagem (UTF-8 quando ausente).
- `wrap`: codifica a mensagem com o charset do `MSH-18` (UTF-8 quando ausente).
- MLLP sobre UTF-16 não é suportado: os bytes `0x0B`, `0x1C` e `0x0D` podem aparecer dentro dos caracteres UTF-16 e quebrar a moldura. Use UTF-8 na rede.

---

### Uso em aplicações (Hl7Processor)

Em aplicações, crie o `Hl7Processor` uma vez (bean singleton ou campo `static final`) e reutilize-o em todas as leituras:

```java
private static final Hl7Processor PROCESSOR = Hl7Handler.builder()
    .withMapping(new File("caminho/para/meu-mapeamento.yaml"))
    .build();

PacienteVO vo = PROCESSOR.read(rawHl7).bindTo(PacienteVO.class);
```

- O `Hl7Processor` é imutável e thread-safe: uma única instância pode atender várias threads sem sincronização.
- Cada `read` faz o parse da mensagem uma única vez. `toJson()`, `toMap()` e `bindTo(...)` usam o mesmo resultado, e o mapa mapeado é calculado uma vez e mantido em cache.
- `readBytes(byte[])` aceita bytes com ou sem moldura MLLP, e `readMllp(InputStream)` lê um quadro por chamada, devolvendo `null` no fim do stream.

### Erros

Todas as exceções da biblioteca estendem `Hl7Exception`, que é não verificada (`RuntimeException`):

- `Hl7Exception`: classe base, no pacote raiz `io.github.tiagoadmstz.hl7handler`.
- `Hl7ParseException`: entrada ausente ou em branco, falha de leitura MLLP e, no v3, XML malformado, com `DOCTYPE` ou fora do namespace `urn:hl7-org:v3`. A subclasse `Hl7V3SchemaValidationException` indica um documento fora do XSD no modo `STRICT`.
- `Hl7BindingException`: falha de serialização ou desserialização JSON, inclusive no `bindTo`.
- `Hl7MappingException` (pacote `mapping`): mapeamento YAML inválido ou ausente.
- `MllpFramingException` (pacote `network`): moldura MLLP violada (truncada, sem `0x0B` ou acima do limite de tamanho).

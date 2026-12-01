---
title: 'S1 — Gerenciar períodos de férias'
type: feature
ticket: ''
created: '2026-12-01'
status: built
baseline_revision: '85b73705c8711903a99f25c044c2b9bf4538dd4a'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 1
context:
  - '{project-root}/AGENTS.md'
  - '{project-root}/_bmad-output/epic-aviso-ferias/prd-epic-aviso-ferias/prd-epic-aviso-ferias.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Não há como registrar as datas de início das férias, base para os avisos. Sucesso: pela página local, um período é cadastrado, listado, editado e excluído, e persiste após reiniciar.

**Approach:** Adicionar à aplicação Spring Boot uma página web local com CRUD de períodos (somente data de início), persistidos no MongoDB (FR-1 a FR-4 do PRD).

## Boundaries & Constraints

**Always:** vários períodos; "hoje" calculado em `America/Sao_Paulo`; validação no servidor; mensagens em pt-BR; aplicação acessível somente pelo próprio computador, sem login; URI só via `MONGO_URI_NUVEM`; testes com dados fictícios e sem tocar o banco da nuvem.

**Decisions:** página renderizada no servidor com Thymeleaf, sem JavaScript obrigatório; testes com MongoDB temporário via Testcontainers (Docker), nunca o banco da nuvem nem containers de outros projetos.

Decisão de 2026-12-01 (revisão 1): a aplicação deve iniciar mesmo com o banco indisponível, inclusive sem internet com URI `mongodb+srv`; a página informa o erro e volta a funcionar quando o banco retorna, sem reiniciar. Nada é gravado sem que o índice único de data esteja garantido.

**Never:** envio de e-mail, agendamento ou histórico de envios (S2); envio imediato e novas tentativas (S3); WhatsApp; data de término ou descrição; Spring Security.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Cadastro | data futura inédita | salvo e exibido na lista | — |
| Hoje ou passado | cadastro ou edição | nada é gravado | recusa e explica |
| Data vazia ou inválida | formulário ou requisição direta | nada é gravado | recusa e explica |
| Data repetida | cadastro ou edição para data de outro período | nada é gravado, mesmo em envios simultâneos | recusa e explica |
| Período já iniciado | data salva ficou no passado | continua listado; pode excluir ou editar para data futura | — |
| Registro inexistente | editar ou excluir id removido | lista inalterada | informa que não existe |
| Banco indisponível | qualquer operação | não confirma | página informa o erro |

</frozen-after-approval>

## Code Map

- `build.gradle` -- Boot 4.2.0, Java 25; já tem webmvc, MongoDB, Lombok e starters de teste.
- `src/main/resources/application.yaml` -- `spring.mongodb.uri` e `database: avisoFerias`; manter.
- `src/main/java/com/br/avisoferias/AvisoFeriasApplication.java` -- classe principal; pacote base `com.br.avisoferias`.
- `src/test/java/com/br/avisoferias/AvisoFeriasApplicationTests.java` -- `contextLoads` hoje conecta no banco da nuvem.

## Tasks & Acceptance

**Execution:**
- [x] `build.gradle` e `src/test/java/com/br/avisoferias/` -- isolar os testes do banco da nuvem, inclusive `contextLoads` -- vem antes de qualquer escrita.
- [x] `src/main/java/com/br/avisoferias/periodo/` -- documento, repositório com data única (índice no banco) e serviço com as validações e um `Clock` injetável -- regras testáveis.
- [x] `src/main/java/com/br/avisoferias/periodo/` e `src/main/resources/` -- página com lista, cadastro, edição, exclusão e mensagens de erro -- FR-1 a FR-4.
- [x] `src/main/resources/application.yaml` -- escutar só em `127.0.0.1`, criar o índice e limitar a espera pelo banco -- acesso local e erro visível.
- [x] `src/test/java/com/br/avisoferias/periodo/` -- testar cada linha da matriz.

**Acceptance Criteria:**
- Given períodos salvos, when a aplicação reinicia, then a lista mostra os mesmos períodos em ordem de data.
- Given um período listado, when o usuário o exclui, then ele sai da lista.
- Given uma página de outra origem, when envia uma alteração para a aplicação local, then a requisição é recusada.
- Given a suíte executada sem `MONGO_URI_NUVEM`, when os testes rodam, then passam.

**Ajuste da revisão 1** (o código das tarefas acima já existe na árvore de trabalho; ajustar, sem refazer):
- [x] `src/main/java/com/br/avisoferias/` e `src/main/resources/application.yaml` -- iniciar sem depender do banco e garantir o índice único antes da primeira gravação, tentando de novo enquanto não conseguir -- a criação do índice na inicialização impede o app de subir.
- [x] `src/test/java/com/br/avisoferias/` -- provar: inicia com banco inacessível e a página mostra o erro; recupera sem reiniciar, com o índice criado antes da gravação; sem índice garantido nada é gravado; inicia com URI `mongodb+srv` de host fictício que não resolve (`.invalid`).

## Implementation Notes

- Isolamento dos testes: `build.gradle` remove `MONGO_URI_NUVEM` e `SPRING_MONGODB_URI` da JVM de teste; `src/test/resources/config/application.yaml` aponta para um host inválido, para execuções pela IDE sem Testcontainers.
- `LocalDate` é gravado como meia-noite UTC (codecs nativos do driver), sem depender do fuso da máquina.
- Não há propriedade do Boot para o tempo de espera: `aviso-ferias.mongodb.limite-de-espera` (5s) é aplicado por um customizer, por etapa do driver. Com o banco pausado, a página de erro levou cerca de 15s.
- Revisão 1: o índice é pedido ao banco antes de todo cadastro e edição, sem guardar estado (também o recria se for apagado com o app aberto). Custa uma ida extra ao banco por gravação. A exclusão não exige o índice, para permitir remover datas repetidas que impeçam sua criação.
- Revisão 1: `ClienteMongoSobDemanda` substitui o bean `MongoClient` do Boot. Com `mongodb+srv`, o driver consulta o DNS ao criar o cliente e só tolera "domínio inexistente"; sem rede a criação falha, e é tentada de novo a cada uso. URI malformada continua impedindo a inicialização.
- Revisão 1, testes: a falta de rede é simulada por um `DnsClientProvider` registrado em `src/test/resources/META-INF/services` (usa a classe interna `JndiDnsClient` para os demais nomes). O host `.invalid` sozinho não reproduz essa falha.
- Verificação da revisão 1: antes da correção, 10 de 55 testes falharam; depois, 55 passaram em execuções repetidas. Teste manual com o jar em porta livre: `.invalid` e banco fora (inicia, responde 503 em cerca de 5s) e recuperação em container descartável. Não testado com a rede real desligada. O banco da nuvem não foi acessado.

## Plan Change Log

- **Revisão 1, 2026-12-01.** Gatilho: com o banco fora na inicialização, a aplicação não subia (intent_gap). Decisão humana: opção B, registrada em Decisions. Alterado: Decisions e tarefas de ajuste. Evita: app fechado quando o computador liga sem internet. Por escolha humana, o código não foi revertido. KEEP: página, validações, índice único como garantia contra envios simultâneos, filtro de origem e frames, isolamento dos testes com Testcontainers e os testes existentes.

## Review Triage Log

Revisão 1 (lente quick), 2026-12-01. Vereditos: high 1, medium 2, low 2, false 0, maybe-false 0.

| Apontamento | Veredito | Rota | Evidência / ação |
|---|---|---|---|
| Asserção sobre `System.getenv` pode imprimir a URI | high | patch | `isNull()` recebia o valor real; asserções removidas. |
| Comentário do YAML de teste promete proteção demais | low | patch | `SPRING_MONGODB_URI` precede o arquivo; comentário corrigido. Testes atuais substituem a conexão. |
| Banco fora na inicialização impede a aplicação de subir | medium | intent_gap | Reproduzido pelo implementador com o banco pausado; a matriz não diz se vale para a inicialização. Aguarda decisão humana. Código não revertido antes da resposta, para não descartar trabalho sem confirmação. |
| Página pode ser embutida em frame de outro site | medium | patch | Não havia `X-Frame-Options` nem `frame-ancestors`; cabeçalhos e teste adicionados. Não testado em navegador. |
| Javadoc do filtro confuso | low | patch | Frase reescrita. |

Revisão 2 (lente quick), 2026-12-01. Vereditos: high 0, medium 0, low 2, false 1, maybe-false 1. O intent_gap da revisão 1 foi decidido (opção B).

| Apontamento | Veredito | Rota | Evidência / ação |
|---|---|---|---|
| Porta 8089 diverge do endereço de verificação do plano | low | patch | `server.port: 8089` está no arquivo; mantida e endereço do plano corrigido. A linha não consta nos relatórios dos subagentes. |
| `spring.mongodb.port: 8089` sem efeito | false | rejeitado | A linha estava no diff revisado, mas não está no `application.yaml` atual; os testes rodaram após a última alteração do arquivo. |
| Falha ao criar o índice mostra "banco indisponível" | low | rejeitado | Confirmado no código; exige duplicatas prévias, índice incompatível ou falta de permissão, improvável no uso diário, e a correção acrescenta tratamento novo. |
| DNS offline com NXDOMAIN pode fixar cliente sem opções do TXT | maybe-false (medium, não verificado) | defer | A falha de autenticação descrita não ocorre com a URI atual sem caminho de banco (padrão `admin`). Falta verificar o restante sem rede real. |

## Design Notes

Sem login, outro site aberto no navegador poderia enviar formulários para `localhost`; validar `Origin`/`Host` nas requisições resolve sem Spring Security. Alterações usam POST, nunca GET.

## Verification

**Commands:**
- `env -u MONGO_URI_NUVEM ./gradlew test` -- expected: BUILD SUCCESSFUL

**Manual checks (if no CLI):**
- Com `./gradlew bootRun`, a página abre em `http://127.0.0.1:8089`. Gravar no banco da nuvem só com confirmação do usuário.

---
title: 'S2 — Receber o aviso diário por e-mail'
type: feature
ticket: ''
created: '2026-12-01'
status: built
baseline_revision: 'd41b74ba722e89fe944477564150b0a5a0ad9dd8'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - '{project-root}/AGENTS.md'
  - '{project-root}/_bmad-output/epic-aviso-ferias/prd-epic-aviso-ferias/prd-epic-aviso-ferias.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Os períodos são cadastrados, mas nenhum aviso é enviado. Sucesso: às 12h, cada período na janela gera um único e-mail correto, e o resultado fica no histórico.

**Approach:** Agendar um envio diário via SMTP do Gmail e registrar cada tentativa no MongoDB (FR-5, FR-6 e M-1 do PRD).

## Boundaries & Constraints

**Always:** 12h em `America/Sao_Paulo`; janela do dia 1º do mês de início até a véspera; no máximo um aviso por período por dia, inclusive após reinício ou execuções simultâneas; destino e credenciais só por variáveis de ambiente; e-mail e credenciais nunca em logs nem no histórico; testes sem Gmail real, sem banco da nuvem e com dados fictícios; a página continua funcionando se o envio falhar.

**Decisions:** variáveis `GMAIL_USUARIO` (remetente), `GMAIL_SENHA_APP` e `AVISO_EMAIL_DESTINO`. Se alguma faltar ou estiver em branco, a aplicação inicia e a página funciona; os avisos ficam desativados, o log informa os nomes ausentes, sem valores, e nada é registrado no histórico.

**Never:** novas tentativas, recuperação ao ligar depois das 12h ou envio imediato (S3); WhatsApp; tela de histórico ou de configuração de e-mail.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Janela | do dia 1º à véspera | um e-mail por período; registro de enviado | — |
| Fora da janela | antes do dia 1º, dia do início ou depois | nada é enviado | — |
| Início no dia 1º | qualquer data | nenhum aviso | — |
| Contagem | 01/10 e 24/10 para 25/10 | "faltam 24 dias" e "falta 1 dia", com a data do início | — |
| Já tentado hoje | reinício, execução repetida ou data editada | nenhum outro envio para o período no dia | — |
| Excluído | antes do envio | nada é enviado | — |
| Falha certa | autenticação ou conexão recusada | registra falha; outros períodos seguem | log sem dados sensíveis |
| Resultado incerto | erro sem saber se o provedor aceitou | registra incerto; não reenvia | log sem dados sensíveis |
| Sem configuração | alguma das três variáveis ausente ou em branco | app inicia, página funciona; nada é enviado nem registrado | log informa só os nomes ausentes |
| Banco indisponível | não é possível reservar o envio do dia | nada é enviado | app segue ativo |

</frozen-after-approval>

## Code Map

- `build.gradle` -- adicionar o starter de e-mail e a dependência de teste SMTP; manter a remoção de variáveis na tarefa `test`.
- `src/main/java/com/br/avisoferias/periodo/` -- `Periodo(id, dataInicio)`, `PeriodoRepository`; `PeriodoService` mostra o padrão de índice único garantido antes de gravar. Não mudar o CRUD.
- `src/main/java/com/br/avisoferias/config/RelogioConfig.java` -- `Clock` a reutilizar.
- `config/ClienteMongoSobDemanda.java` -- a aplicação precisa continuar iniciando sem banco.
- `src/main/resources/application.yaml` -- manter porta 8089 e acesso local.
- `src/test/resources/config/application.yaml`, `MongoTemporarioConfig`, `RelogioAjustavel` -- isolamento e utilitários de teste.

## Tasks & Acceptance

**Execution:**
- [x] `build.gradle` e `src/test/resources/config/application.yaml` -- dependências e testes sem acesso ao Gmail -- vem antes de qualquer envio.
- [x] `src/main/java/com/br/avisoferias/aviso/` -- histórico com unicidade por período e dia; reservar o dia antes de enviar e só enviar se a reserva for gravada -- sem duplicidade.
- [x] `src/main/java/com/br/avisoferias/aviso/` -- janela, contagem, mensagem, envio e agendamento diário -- FR-5 e FR-6.
- [x] `src/main/resources/application.yaml` -- SMTP do Gmail com TLS, tempos limite e variáveis de ambiente.
- [x] `src/test/java/com/br/avisoferias/aviso/` -- cobrir cada linha da matriz, o horário do agendamento e a ausência do destino em logs e histórico.

**Acceptance Criteria:**
- Given uma tentativa de aviso, when consulto o histórico, then há período, dia, horário e resultado, sem endereço de e-mail.
- Given a suíte executada sem variáveis de banco ou e-mail, when os testes rodam, then passam.

## Implementation Notes

- Unicidade pelo `_id` (`periodoId:dia`) na coleção `avisos`; dispensa criar índice antes de gravar.
- O agendamento aciona a cada minuto (cron em `America/Sao_Paulo`) e só age no minuto das 12h, com folga de 1s para disparo adiantado. Motivo: o Spring agenda o cron como espera monotônica, que no macOS não deve avançar durante a suspensão; um cron único às 12h poderia sair horas depois. A suspensão não foi simulada. Computador suspenso ou desligado nesse minuto perde o aviso (recuperação é S3).
- `FALHA` somente para autenticação, montagem da mensagem e falha ao conectar. Os demais erros, inclusive a recusa pelo servidor durante a transmissão, são `INCERTO`.
- `aviso-ferias.aviso.cron` existe para os testes desligarem o agendamento (`-`).
- `env -u MONGO_URI_NUVEM ./gradlew test --rerun-tasks`: BUILD SUCCESSFUL, 105 testes. Envio real pelo Gmail e banco da nuvem não exercitados.

## Plan Change Log

## Review Triage Log

Revisão 1 (lente quick), 2026-12-01. Vereditos: high 0, medium 0, low 2, false 1, maybe-false 0. Verificação por leitura do código.

| Apontamento | Veredito | Rota | Evidência / ação |
|---|---|---|---|
| Recusa explícita do servidor SMTP registrada como `INCERTO` | low | rejeitado | `falhaCerta` exige causa comum às mensagens; falhas por mensagem não a têm (comportamento da biblioteca não reproduzido). Na S2 muda só o rótulo; não há reenvio. Distinguir exige novos ramos. Reavaliar ao planejar a S3. |
| Resultado conhecido se perde se a atualização do histórico falhar | low | rejeitado | O registro fica `PENDENTE` e não há reenvio; evento raro, e tratar exige novo ramo. |
| `naJanela` fora do tratamento por período falha com data nula | false | rejeitado | `PeriodoService.validar` impede gravar período sem data; o app não tem outro caminho que produza esse estado. |

## Design Notes

A reserva fica pendente até haver resultado; se o app cair no meio, vale como incerta (não reenvia). Distinguir falha certa de incerta permite à S3 repetir só a primeira; na dúvida, é incerta. Exceções de e-mail podem conter o endereço: registrar só o tipo.

## Verification

**Commands:**
- `env -u MONGO_URI_NUVEM ./gradlew test` -- expected: BUILD SUCCESSFUL

**Manual checks (if no CLI):**
- Envio real pelo Gmail e gravação no banco da nuvem somente com confirmação do usuário.

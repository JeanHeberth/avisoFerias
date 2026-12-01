---
title: 'S3 — Não perder o aviso do dia'
type: feature
ticket: ''
created: '2026-12-01'
status: built
baseline_revision: 'dd2e2efaec16dd6748904d7f915712e1074988fa'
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

**Problem:** O aviso se perde se o envio falhar, se o app não estiver ativo no minuto das 12h ou se o período for salvo depois desse horário. Sucesso: nesses casos o aviso devido sai no mesmo dia, uma única vez.

**Approach:** A partir das 12h, até o fim do dia, enviar o que estiver devido: imediatamente ao salvar um período e repetindo apenas o que comprovadamente não saiu (FR-7 e FR-8 do PRD).

## Boundaries & Constraints

**Always:** dia e hora em `America/Sao_Paulo`; mesma janela e mensagem atuais, com contagem do dia do envio; no máximo um e-mail por período por dia, mesmo com execuções simultâneas ou reinício; resultado `INCERTO` ou `PENDENTE` nunca é reenviado; salvar um período não espera nem depende do e-mail; sem configuração de e-mail, nada é enviado nem registrado; dados sensíveis fora de logs e histórico; testes sem Gmail real e sem banco da nuvem.

**Decisions:** (1) uma `FALHA` é repetida a cada 15 minutos desde a última tentativa, até o envio dar certo ou o dia acabar. (2) Recusa comprovada do servidor, em que ele informa não ter aceitado a mensagem, é `FALHA`, temporária ou permanente; sem essa comprovação, é `INCERTO`. (3) Se no dia já há aviso `ENVIADO`, `INCERTO` ou `PENDENTE` para a mesma data de férias, outro período com essa data (excluído e recadastrado) não recebe e-mail; para isso o histórico passa a guardar a data de início.

**Never:** reenviar avisos de dias passados; enviar antes das 12h; WhatsApp; tela de histórico; manter o computador ligado ou iniciar o app com o sistema.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Salvar após 12h | cadastro ou edição que deixa o período na janela, sem tentativa hoje | envia imediatamente | página confirma mesmo se o envio falhar |
| Salvar antes das 12h | período na janela | envia a partir das 12h | — |
| Já enviado hoje | edição, reinício ou nova verificação | nada é reenviado | — |
| App voltou após 12h | início ou retorno de suspensão no mesmo dia | envia o que está devido | — |
| Dia perdido | app ativo só no dia seguinte | somente o aviso do dia atual, se devido | — |
| Falha certa | registro `FALHA` hoje | tenta de novo 15 min após a última tentativa; sucesso encerra | registro reflete o último resultado |
| Recusa comprovada | servidor recusa remetente, destinatário ou a mensagem | registra `FALHA` e repete | log sem dados sensíveis |
| Mesma data recadastrada | já há `ENVIADO`, `INCERTO` ou `PENDENTE` hoje para a data | nada é enviado; se só há `FALHA`, pode enviar | — |
| Resultado desconhecido | `INCERTO` ou `PENDENTE` | não reenvia | — |
| Excluído ou fora da janela | antes de nova tentativa | nada é enviado | — |
| Banco indisponível | a partir das 12h | nada é enviado; volta a verificar no mesmo dia | app segue ativo |

</frozen-after-approval>

## Code Map

Caminhos sob `src/main/java/com/br/avisoferias/`.

- `aviso/AgendamentoDoAviso.java` -- já roda a cada minuto, mas só age no minuto das 12h.
- `aviso/AvisoDiarioService.java` -- laço por período, releitura e `naJanela`; reutilizar.
- `aviso/HistoricoDeAvisos.java`, `Aviso.java` -- um registro por `periodoId:dia`; `reservar` por insert.
- `aviso/EnvioDeEmail.java` -- `falhaCerta` define o que é `FALHA`.
- `periodo/PeriodoService.java`, `PeriodoController.java` -- ponto de cadastro e edição; não mudar as validações. O pacote `periodo` não deve depender de `aviso`.
- Testes: `src/test/java/com/br/avisoferias/aviso/` -- `RelogioAjustavel`, GreenMail e `SmtpQueDerruba`.

## Tasks & Acceptance

**Execution:**
- [x] `aviso/HistoricoDeAvisos.java` e `Aviso.java` -- retomar uma `FALHA` por atualização atômica, com horário, número de tentativas e data de início; barrar a mesma data já enviada ou desconhecida no dia, inclusive em execuções simultâneas -- sem duplicidade.
- [x] `aviso/AgendamentoDoAviso.java` e `AvisoDiarioService.java` -- agir a partir das 12h e repetir falhas a cada 15 minutos -- FR-8.
- [x] `periodo/` e `aviso/` -- publicar evento após salvar e enviar em segundo plano -- FR-7.
- [x] `aviso/EnvioDeEmail.java` -- classificar a recusa comprovada, confirmando no código da biblioteca como ela chega.
- [x] `src/test/java/com/br/avisoferias/aviso/` -- cobrir cada linha da matriz e ajustar testes que presumem envio só às 12h.

**Acceptance Criteria:**
- Given um envio lento ou com falha, when o usuário salva um período, then a página responde sem aguardar o envio.
- Given a suíte sem variáveis de banco ou e-mail, when os testes rodam, then passam.

## Implementation Notes

- A regra das 12h saiu do agendador e fica em `AvisoDiarioService`, que relê o horário antes de cada reserva. O agendador e o evento `PeriodoSalvo` apenas chamam a verificação.
- A unicidade por data usa o índice parcial único `diaEDataSemFalha` (`dia`, `dataInicio`; somente `PENDENTE`, `ENVIADO` e `INCERTO`), garantido antes de cada reserva. O filtro com `$in` exige MongoDB 6.0 ou superior.
- A repetição aceita folga de 5s, para sair no disparo de 15 minutos, e não no de 16.
- Registros da S2 não têm `dataInicio` nem `tentativas` (`tentativas` é `Integer`) e ficam fora do índice. Só no dia da atualização, excluir e recadastrar a data de um aviso gravado pela S2 permitiria um segundo e-mail.
- Recusa comprovada: resposta 4xx ou 5xx em `SMTPSendFailedException` (`MAIL`, `DATA`, fim da mensagem) ou em `SMTPAddressFailedException` (`RCPT`). `org.eclipse.angus:angus-mail` passou a ser dependência de compilação.

## Plan Change Log

## Review Triage Log

Revisão 1 (lente quick), 2026-12-01. Vereditos: high 0, medium 0, low 4, false 0, maybe-false 0. Comportamento interno da biblioteca avaliado por leitura, sem reprodução.

| Apontamento | Veredito | Rota | Evidência / ação |
|---|---|---|---|
| Recusa vira `INCERTO` se o RSET seguinte falhar | low | rejeitado | Implementador e revisor leram o mesmo caminho na biblioteca. Raro; sem o código da recusa não há comprovação e não reenviar é o lado conservador. Contornar exige tratamento novo no transporte. |
| Repetição pode cair no 16º minuto | low | rejeitado | Com disparo por minuto, ocorre quando no 15º disparo ainda não se completaram 15 min (menos a folga de 5s) desde o horário gravado; o atraso é de até cerca de um minuto. O comentário da folga cobre só o atraso pequeno. |
| `tentativas` de `FALHA` antiga da S2 fica 1 | low | rejeitado | `$inc` em campo ausente; só registros antigos, sem efeito no envio; corrigir exige ramo extra. |
| Mesma data recadastrada não considera registros da S2 | low | rejeitado | Registros sem `dataInicio` ficam fora do índice; exige envio pela S2, atualização e recadastro no mesmo dia. Improvável, e a correção exige tratamento de legado. |

## Design Notes

Uma só regra ("devido, 12h ou mais, sem resultado final hoje") atende ao envio imediato e à recuperação; o evento ao salvar apenas antecipa a verificação. Antes de repetir, a passagem de `FALHA` para `PENDENTE` precisa ser condicional, para só uma execução vencer.

## Verification

**Commands:**
- `env -u MONGO_URI_NUVEM ./gradlew test` -- expected: BUILD SUCCESSFUL

**Manual checks (if no CLI):**
- Envio real pelo Gmail, banco da nuvem e teste de suspensão somente com o usuário.

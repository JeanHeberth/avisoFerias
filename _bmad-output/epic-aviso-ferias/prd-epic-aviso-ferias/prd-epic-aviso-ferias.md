---
title: "Aviso de férias"
template: prd-epic
label: "Epic PRD"
version: 1.1.0
status: final
created: "2026-12-01"
updated: "2026-12-01"
sources:
  - AGENTS.md
---

# Aviso de férias

## Table of Contents

- [Context](#context) — problema, escopo, resultados esperados
- [Journeys and flows](#journeys-and-flows) — cadastro, recebimento, alteração
- [Requirements](#requirements) — requisitos funcionais
- [Rules, edge cases and failure modes](#rules-edge-cases-and-failure-modes) — datas, envio, falhas
- [Instrumentation](#instrumentation) — como comprovar que funciona
- [Seams](#seams) — e-mail e banco de dados
- [Chunky story slice map](#chunky-story-slice-map) — divisão em stories
- [Open questions](#open-questions) — pendências

## Context

**Problema:** o usuário quer ser lembrado, nos dias que antecedem as férias, de quantos dias faltam. Não há sistema de RH; as datas são cadastradas manualmente. Uso pessoal, um único usuário.

**Fora da primeira versão:** WhatsApp, integração com RH, outros usuários, login e hospedagem do sistema na nuvem. O sistema roda no computador do usuário.

**Resultado a comprovar**:

| Resultado | Passable | Good | Excellent | Como medir |
|---|---|---|---|---|
| **KR-1 — Avisos entregues:** avisos devidos, em dias com o sistema ligado em algum momento a partir das 12h, com envio concluído | 90% | 98% | 100% | Histórico de envios (M-1) |

**Invariantes** (passa ou falha):

- **INV-1 — Sem duplicidade:** no máximo um aviso por período por dia.
- **INV-2 — Dados protegidos:** o e-mail de destino não aparece em logs; credenciais não ficam no repositório; testes usam dados fictícios.

## Journeys and flows

**UJ-1 — Ser lembrado das férias.** O usuário marcou férias para 25/10/2026.

1. Em junho de 2025, abre a página local, informa a data de início e salva. A página mostra o período na lista. (FR-1, FR-2)
2. Em 01/10/2026, às 12h, recebe um e-mail dizendo que faltam 24 dias para as férias de 25/10/2026. (FR-5, FR-6)
3. Todo dia, às 12h, recebe a contagem atualizada. (FR-5, FR-6)
4. Em 24/10, recebe o último aviso: falta 1 dia. Em 25/10 não chega nada. (FR-5, FR-6)

**UJ-2 — Ajustar o planejamento.** O usuário tem vários períodos cadastrados e um deles muda.

1. Abre a lista e vê seus períodos. (FR-2)
2. Edita a data de início, ou exclui o período. A lista mostra o resultado. (FR-3, FR-4)
3. Os próximos avisos seguem a lista atualizada. (FR-5)

**Fluxos alternativos:** cadastro já no período de avisos (FR-7) e falha ou sistema desligado às 12h (FR-8).

```mermaid
flowchart TD
  A[Verificar um período] --> B{Hoje está entre o dia 1º do mês das férias e a véspera?}
  B -- Não --> C[Sem envio]
  B -- Sim --> D{Já houve aviso hoje?}
  D -- Sim --> C
  D -- Não --> E{São 12h ou mais, ou o período acabou de ser cadastrado ou editado?}
  E -- Não --> F[Aguardar 12h]
  F --> G[Enviar e-mail]
  E -- Sim --> G
  G --> H{Resultado do envio}
  H -- Concluído --> I[Registrar envio]
  H -- Falhou --> J[Tentar novamente no mesmo dia]
  J --> G
  H -- Incerto --> K[Registrar e não reenviar]
```

*Decisão de envio para cada período. O cadastro antes das 12h aguarda o horário; as tentativas terminam na virada do dia.*

## Requirements

**Períodos de férias**

- **FR-1 — Cadastrar período:** o usuário pode cadastrar, na página web, um período informando somente a data de início; pode haver vários períodos. Resultado: o período é salvo e continua disponível depois de reiniciar o sistema.
- **FR-2 — Listar períodos:** o usuário pode ver na página todos os períodos cadastrados com suas datas de início.
- **FR-3 — Editar período:** o usuário pode alterar a data de início de um período. Resultado: os avisos seguintes usam a nova data.
- **FR-4 — Excluir período:** o usuário pode excluir um período. Resultado: ele sai da lista e não gera novos avisos.

**Avisos**

- **FR-5 — Aviso diário:** o usuário pode receber, às 12h, um e-mail por período, todos os dias a partir do dia 1º do mês de início até a véspera, no destino definido na configuração do ambiente.
- **FR-6 — Conteúdo do aviso:** o usuário pode ver no e-mail a data de início e quantos dias de calendário faltam. Exemplo: em 24/10, para férias em 25/10, falta 1 dia.
- **FR-7 — Envio imediato:** o usuário pode receber o aviso do dia imediatamente quando cadastra, depois das 12h, um período que já está na janela de avisos.
- **FR-8 — Recuperação no mesmo dia:** o usuário pode receber o aviso ainda no mesmo dia quando o envio falha ou o sistema está desligado às 12h; o sistema tenta novamente, inclusive ao voltar a funcionar. Avisos de dias passados não são reenviados.

## Rules, edge cases and failure modes

| Caso | O que o produto faz |
|---|---|
| Horário | 12h, horário de Brasília. |
| Férias que começam no dia 1º | Não geram aviso, inclusive no envio imediato. Comportamento aceito pelo usuário. |
| Dia do início | Não há aviso. |
| Cadastro antes das 12h, na janela de avisos | O primeiro aviso sai às 12h. |
| Vários períodos na janela | Cada período gera o próprio aviso, no máximo um por dia. |
| Edição depois das 12h que coloca o período na janela | Envia imediatamente, se o período ainda não teve aviso no dia. |
| Edição de período que já teve aviso hoje | Não envia outro hoje, mesmo com nova data. |
| Exclusão antes do envio ou durante as tentativas | Nenhum novo envio ou tentativa para o período. |
| Data de início hoje ou no passado | A página recusa e explica o motivo. |
| Data vazia ou inválida | A página recusa e explica o motivo. |
| Duas entradas com a mesma data | A página recusa a segunda. |
| Período cujas férias já começaram | Continua na lista até ser excluído, sem gerar avisos. |
| Não há como saber se o provedor aceitou o e-mail | Não reenvia, para preservar INV-1, mesmo com risco de perder o aviso do dia. |
| Sistema desligado das 12h até o fim do dia | O aviso daquele dia é perdido. |
| Banco de dados indisponível | A página informa o erro e não confirma a operação; os envios são tentados novamente no mesmo dia. |
| Acesso à página | Sem login, acessível somente pelo próprio computador. |

## Instrumentation

- **M-1 — Histórico de envios:** para cada aviso tentado, registrar período, dia, horário e resultado, sem o endereço de e-mail. Serve para medir KR-1, verificar INV-1 e evitar reenvio após reiniciar. O usuário consulta quando quiser conferir; a primeira versão não tem tela para isso.
- Dias em que o sistema não ficou ligado em nenhum momento a partir das 12h não entram no cálculo de KR-1.

## Seams

| Outro lado | O que o produto precisa | Responsável | Se estiver indisponível |
|---|---|---|---|
| Gmail | Enviar mensagens ao destino configurado | Usuário (conta e credenciais) | Nova tentativa no mesmo dia (FR-8) |
| MongoDB na nuvem | Guardar períodos e histórico de envios | Usuário | Não confirmar operações; tentar o envio novamente no mesmo dia |

O sistema é local, mas o banco está na nuvem: cadastrar e enviar dependem de internet.

## Chunky story slice map

| Story | Resultado | Jornadas |
|---|---|---|
| **S1 — Gerenciar períodos** | Cadastrar, listar, editar e excluir pela página local | UJ-1 passo 1; UJ-2 passos 1 e 2 |
| **S2 — Receber o aviso diário** | E-mail correto às 12h, na janela, com histórico e sem duplicidade | UJ-1 passos 2 a 4; UJ-2 passo 3 |
| **S3 — Não perder o aviso do dia** | Envio imediato e recuperação no mesmo dia | Fluxos alternativos |

**100% FR Coverage Matrix**

| Item | Story |
|---|---|
| FR-1 | S1 |
| FR-2 | S1 |
| FR-3 | S1 |
| FR-4 | S1 |
| FR-5 | S2 |
| FR-6 | S2 |
| FR-7 | S3 |
| FR-8 | S3 |
| M-1 | S2 |

## Open questions

- **OQ-2 — WhatsApp:** o número de teste da Cloud API serve para uso contínuo, com um modelo de mensagem adequado? Há exigência de verificação e qual é o custo no Brasil? Responsável: usuário. Revisitar antes de planejar o WhatsApp, que está fora da primeira versão; não bloqueia esta entrega.

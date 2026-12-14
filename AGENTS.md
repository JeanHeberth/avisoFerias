<!-- bmad:context -->
<!-- Verificado em 2026-12-01 contra 660f989. Gerenciado por bmad-project-context; edições dentro deste bloco são substituídas no refresh. Mantenha fora dos marcadores o que quiser preservar. -->

## avisoFerias

Sistema que avisa por e-mail quantos dias faltam para o início das férias. Uso pessoal e execução local, em Java com Spring Boot e MongoDB. WhatsApp está fora da primeira versão. Requisitos e planos ficam em `_bmad-output/epic-aviso-ferias/`.

## Policy

- Não registre e-mail ou telefone em logs; não use dados reais em testes, use dados fictícios.
- Nunca grave credenciais no repositório; use variáveis de ambiente ou, para o e-mail, o `.env` local ignorado pelo Git (modelo sem valores: `.env.example`). Não exiba o conteúdo do `.env` nem o valor de `MONGO_URI_NUVEM`.
- Em erros de e-mail ou banco, registre só o tipo do erro: a mensagem pode expor dados.
- Envie e-mail real somente com confirmação do usuário.
- A aplicação não tem login: mantenha `server.address: 127.0.0.1` e o `OrigemLocalFilter`; altere dados somente por POST.
- Por padrão o `OrigemLocalFilter` só aceita o computador local. O acesso por rede privada (Tailscale) só vale com `AVISO_HOSTS_PERMITIDOS` e `AVISO_REDES_PERMITIDAS` (propriedades `aviso-ferias.acesso.*`), definidas no ambiente do Tomcat; não grave esses valores no repositório nem aceite redes públicas.

## Where things are

- Antes de mudar uma regra de período ou de aviso, leia `_bmad-output/epic-aviso-ferias/prd-epic-aviso-ferias/prd-epic-aviso-ferias.md` e os `plan-s*.md` da pasta do epic.

## Running and verifying

- O MongoDB vem da variável de ambiente `MONGO_URI_NUVEM`: não a substitua por `localhost` nem por uma URI fixa. Ela aponta para um banco na nuvem; confirme com o usuário antes de gravar ou apagar dados, inclusive por testes.
- `./gradlew test` exige Docker e usa MongoDB temporário e SMTP local: não prova a conexão com a nuvem nem o envio pelo Gmail. Rode pelo Gradle; pela IDE, variáveis `SPRING_*` do ambiente vencem a configuração de teste.
- Iniciar o app (`bootRun` ou IDE) usa o banco da nuvem e, com o Gmail configurado, a partir das 12h pode enviar e-mails reais na hora; confirme antes.
- O app usa devtools: antes de compilar, verifique se há um na porta 8089. Se houver, compile e teste em uma cópia sem o `.env`, para não reiniciá-lo; não o encerre.

## Conventions that differ from defaults

- Carregue o `.env` somente em `AvisoFeriasApplication.main`, nunca pelo `application.yaml`: os testes leriam as credenciais reais.
- Obtenha a hora pelo `Clock` injetado e aplique `America/Sao_Paulo`.
- `periodo` não depende de `aviso`; avise sobre gravações pelo evento `PeriodoSalvo`.
- O app deve iniciar sem banco: não crie índices na inicialização; garanta o índice único antes de gravar (`PeriodoService`, `HistoricoDeAvisos`).
- No máximo um e-mail por período e por data de férias a cada dia: reserve antes de enviar. Repita somente `FALHA`, após 15 minutos; nunca reenvie `INCERTO` ou `PENDENTE`. Na dúvida, use `INCERTO`.
- As páginas devem funcionar sem JavaScript.

<!-- /bmad:context -->

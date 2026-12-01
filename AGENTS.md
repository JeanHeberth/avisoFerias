<!-- bmad:context -->
<!-- Verificado em 2026-12-01; repositório ainda sem commits (sem SHA). Gerenciado por bmad-project-context; edições dentro deste bloco são substituídas no refresh. Mantenha fora dos marcadores o que quiser preservar. -->

## avisoFerias

Sistema para avisar, por e-mail e WhatsApp, quantos dias faltam para o início das férias. API em Java com Spring Boot e MongoDB. As regras de aviso e os envios ainda não foram implementados. Os documentos de planejamento ficam em `_bmad-output/`.

## Policy

- Não registre e-mail ou telefone em logs; não use dados reais em testes, use dados fictícios.
- Nunca grave credenciais no repositório; use variáveis de ambiente. Não exiba o valor de `MONGO_URI_NUVEM`.

## Running and verifying

- O MongoDB vem da variável de ambiente `MONGO_URI_NUVEM`: não a substitua por `localhost` nem por uma URI fixa. Ela aponta para um banco na nuvem; confirme com o usuário antes de gravar ou apagar dados, inclusive por testes.
- `./gradlew test` pode passar com o MongoDB inacessível: não use `contextLoads` como prova de que a conexão ou a persistência funciona.

<!-- /bmad:context -->

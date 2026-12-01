- source_plan: `_bmad-output/epic-aviso-ferias/plan-s1-gerenciar-periodos.md`
  summary: Verificar se, iniciando sem internet com URI mongodb+srv, o app se recupera sem reiniciar também quando o DNS responde "domínio inexistente".
  evidence: Maybe-false (severidade medium, não verificada); pela leitura do driver, o cliente seria criado sem as opções do registro TXT e mantido. Resolve a dúvida iniciar o app offline com a URI real, reconectar e apenas abrir a lista (a inicialização não cria índice nem grava).

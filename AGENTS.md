# Carol Finance

Assistente financeiro pessoal gratuito, executado localmente. O primeiro
fluxo é registrar e consultar receitas e despesas pela API REST. O núcleo
financeiro deve funcionar mesmo com Telegram e IA indisponíveis.

## Como trabalhar

- Responda em português. Antes de cada etapa, explique o objetivo, os
  conceitos envolvidos e os arquivos afetados. Faça mudanças pequenas.
- Explique o fluxo do código, execute os testes possíveis e relate resultados
  reais e limitações. Inclua instruções locais, exemplos de Postman para
  APIs e uma mensagem de commit. Aguarde validação antes de mudar de fase.
- Preserve o projeto existente. Não faça alterações destrutivas nem envie
  mudanças diretamente à main sem autorização.
- Informe custos, limites comerciais e requisitos de infraestrutura antes
  de adotar tecnologias. Não use serviços pagos sem autorização.

## Ambiente e validação

- Use JDK 21 no JAVA_HOME, no SDK da IDE e no Maven. Confira java -version
  e `.\mvnw.cmd -v` no PowerShell. Em Unix, use `sh mvnw -v`.
- Use H2 em arquivo por padrão, sem instalação. O perfil postgres é opcional.
  Para postgres, defina DB_USERNAME e DB_PASSWORD no
  ambiente do processo. DB_URL aceita uma URL JDBC e usa
  jdbc:postgresql://localhost:5432/carol_finance por padrão.
  O Spring não carrega arquivos .env automaticamente.
- Use uma conta dedicada sem privilégios administrativos, com acesso ao
  banco e permissão para criar e alterar objetos no schema da aplicação.
- Rode `.\mvnw.cmd clean verify` ou `sh mvnw clean verify` com H2 isolado
  em memória (perfil test). Nunca direcione testes para produção.
- Use apenas dados fictícios. A API atual é local, sem autenticação e
  com um só conjunto de lançamentos. Implemente isolamento antes de compartilhar.
- Prefira versões gerenciadas pelo Spring Boot. Verifique compatibilidade
  do JDK, PostgreSQL, Flyway e, quando aplicável, Spring AI antes de mudar
  dependências ou versões.

## Arquitetura e testes

- Mantenha um monólito Spring Boot em com.carolfinance. Organize por
  funcionalidade e crie camadas conforme necessário. Evite infraestrutura
  adicional, microserviços, frontend, RAG e banco vetorial no MVP.
- Controllers recebem DTOs validados com Jakarta Validation. Serviços
  concentram regras e transações. Repositórios usam Spring Data JPA e
  Hibernate. Trate exceções globalmente e documente os contratos REST.
- Mantenha Flyway Community ativo e Hibernate em validate. Crie migrações
  em src/main/resources/db/migration com nomes como V1__descricao.sql.
  Preserve migrações aplicadas. Teste criação e evolução do schema.
- Use JUnit e Mockito para regras isoladas e H2 em memória para
  integração. Cubra limites, duplicidades, autorizações e isolamento.

## Integridade financeira e privacidade

- Calcule no Java com BigDecimal e persista em NUMERIC. Defina moeda,
  escala, arredondamento e períodos. Separe realizado, previsto, orçamento,
  saldo e limite de crédito. Simulações não geram lançamentos reais.
- Não duplique compra e pagamento de fatura. Transferências próprias não
  são consumo nem renda nova. Permita corrigir lançamentos.
- Obtenha a identidade do contexto autenticado. Verifique propriedade em
  leituras e escritas, inclusive por ID. Metas compartilhadas não dão
  acesso às finanças privadas dos participantes.
- Use variáveis de ambiente para segredos. Nunca versione ou registre em
  logs senhas, tokens, mensagens, telefones ou dados financeiros pessoais.
  Use somente dados fictícios em testes, exemplos e commits.

## Integrações futuras

- Use Telegram Bot API por long polling, sem webhook público. Restrinja o
  bot a usuários autorizados. Associe o remetente à conta verificada.
  Garanta idempotência por bot e update_id, inclusive em reentregas e lotes.
  Se adotar webhooks no futuro, valide a autenticidade antes de processar.
- Bots do Telegram não têm criptografia de ponta a ponta. Não solicite
  credenciais bancárias nem dados completos de cartões.
- Use Spring AI com Ollama local. Escolha um modelo compatível com o
  hardware e com chamadas de ferramentas. Exponha apenas ferramentas Java
  controladas que reutilizem os serviços. A IA não acessa o banco, escolhe
  usuários, inventa valores ou altera dados sem validação. Peça confirmação
  em ambiguidades relevantes e baseie respostas em dados do backend.

## Ordem de entrega

0. Validar ambiente, dependências, banco, Flyway e inicialização.
1. Entregar usuários, categorias e registro e consulta de movimentações via REST.
2. Calcular resumos, orçamento, metas, projeções e simulações em Java.
3. Integrar Telegram com autorização e controle de duplicidades.
4. Validar Ollama, Spring AI, respostas estruturadas e ferramentas.
5. Adicionar conversa, onboarding gradual, lotes, classificação e confirmações.
6. Evoluir lembretes opcionais, cartões, parcelas, metas compartilhadas,
   relatórios, segurança, documentação e avaliação de hospedagem gratuita.

# Carol Finance

Agente financeiro pessoal integrado ao WhatsApp. Use Java 21, Spring Boot,
Maven Wrapper e PostgreSQL local, sem Docker.

## Ambiente e validação

- Configure JAVA_HOME e o SDK da IDE para o JDK 21. Confirme com
  `./mvnw.cmd -v` no PowerShell. Em Unix, use `./mvnw`.
- Defina DB_USERNAME e DB_PASSWORD no ambiente do processo. DB_URL aceita
  uma URL JDBC e usa jdbc:postgresql://localhost:5432/carol_finance por padrão.
  O Spring não carrega arquivos .env automaticamente.
- Use uma conta dedicada sem privilégios administrativos, com acesso ao
  banco e permissão para criar e alterar objetos no schema da aplicação.
- Antes de `./mvnw.cmd clean verify`, aponte DB_URL para um banco PostgreSQL
  de teste isolado. O teste de contexto executa o Flyway. Nunca use produção.
- Informe quais verificações executou e quaisquer falhas ou limitações.

## Implementação

- Organize os módulos por funcionalidade em com.carolfinance. Separe a
  integração com WhatsApp das regras financeiras e da persistência.
- Prefira versões gerenciadas pelo Spring Boot. Valide entradas com Jakarta
  Validation e delimite transações nos serviços.
- Mantenha Flyway ativo e Hibernate em validate. Crie migrações em
  src/main/resources/db/migration com nomes como V1__descricao.sql.
  Preserve migrações já aplicadas e teste a evolução do schema.
- Use BigDecimal e NUMERIC para valores monetários. Especifique moeda,
  escala e arredondamento. Teste limites e isolamento entre usuários.
- Verifique a autenticidade dos webhooks antes de processá-los. Garanta
  idempotência pelo identificador da mensagem para evitar duplicidades.
- Nunca versione ou registre senhas, tokens, mensagens, telefones ou dados
  financeiros. Use variáveis de ambiente para segredos e dados fictícios
  nos testes.

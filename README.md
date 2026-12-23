# Carol Finance

API local para uma pessoa, em Java 21. Use dados fictícios. Qualquer processo
local com acesso à porta pode ler e criar lançamentos. Ainda não há login.

## Executar no PowerShell

Na raiz do projeto, execute `.\mvnw.cmd spring-boot:run`. Na primeira execução
o Maven baixa as dependências. Aguarde `Started CarolFinanceApplication`.
Para parar, use Ctrl+C. No Linux use `sh mvnw spring-boot:run`.

O perfil padrão local usa H2 em arquivo. O Flyway cria a tabela na primeira
execução. A pasta dados/ fica no diretório de execução, fora do Git. Reinicie
na mesma pasta para acessar o mesmo histórico. Não abra duas instâncias
sobre o mesmo arquivo.

## Testar no Postman

Use POST em http://127.0.0.1:8080/api/movimentacoes com Body → raw → JSON.

```json
{
  "descricao": "Uber",
  "tipo": "DESPESA",
  "valor": 35.50,
  "categoria": "Transporte",
  "data": "2026-12-11"
}
```

O retorno 201 inclui o ID. Para registrar uma entrada, use RECEITA.
Todos os campos são obrigatórios. Informe reais positivos com até 13 dígitos
inteiros e duas casas decimais. A categoria é texto livre. Dados inválidos
retornam 400. Cada envio válido cria um registro, inclusive se repetir o POST.

Use GET no mesmo endereço para consultar a lista por data decrescente e,
em caso de empate, pelo ID mais recente. O histórico começa vazio (`[]`).

## Como funciona

O controller recebe o JSON em NovaMovimentacao e valida os campos. O serviço
abre a transação e usa o repositório JPA para salvar ou consultar a entidade.
MovimentacaoResposta define o JSON de saída.

Execute `.\mvnw.cmd clean verify` para testar em H2 em memória.
O perfil opcional postgres usa DB_USERNAME, DB_PASSWORD e DB_URL.
Ao ativá-lo, o Flyway aplicará a migração no banco escolhido. Os dados do
H2 não serão copiados automaticamente.

## Resumo financeiro

No Postman, envie GET para `/api/movimentacoes/resumo` na mesma porta da
listagem, sem corpo. A consulta soma todo o histórico em reais. O saldo
é a diferença entre receitas e despesas registradas e pode ser negativo.
Com o histórico vazio, os quatro campos retornam zero.

```json
{
  "totalReceitas": 3000.00,
  "totalDespesas": 1305.00,
  "saldo": 1695.00,
  "quantidadeMovimentacoes": 5
}
```

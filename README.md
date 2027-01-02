# Carol Finance

[Ativar Telegram e Ollama no Windows](TELEGRAM.md)
API Java 21 restrita ao computador local. Use dados fictícios. O HTTP Basic
não cifra o tráfego. Mantenha o servidor em 127.0.0.1 e o CORS desabilitado.
Quem controla o arquivo H2 ou a configuração do processo tem acesso aos dados.

## Atualizar e executar

Pare a aplicação e faça uma cópia privada de dados/ antes de atualizar.
A migração V2 atribui os lançamentos antigos à conta reservada local.
No terminal PowerShell da raiz, use uma senha exclusiva com pelo menos
12 caracteres. A senha vale para o processo iniciado nesse terminal.

```powershell
$env:CAROL_SENHA_LOCAL = (Get-Credential -UserName local -Message "Defina a senha local").GetNetworkCredential().Password
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"
```

Para iniciar pelo IntelliJ, configure CAROL_SENHA_LOCAL no ambiente da
execução privada, sem compartilhar a configuração. Sem senha válida, a
conta local fica bloqueada. Não envie senhas pelo chat nem pelo Git.
Use Ctrl+C para parar. Se desejar remover a variável do terminal após parar,
execute `Remove-Item Env:CAROL_SENHA_LOCAL`.

O perfil padrão local usa H2 em arquivo. O Flyway cria a tabela na primeira
execução. A pasta dados/ fica no diretório de execução, fora do Git. Reinicie
na mesma pasta para acessar o mesmo histórico. Não abra duas instâncias
sobre o mesmo arquivo.

## Testar no Postman

Escolha Authorization → Basic Auth e use local e a senha definida acima.
Inclua o cabeçalho `X-Carol-API: 1` em POST, PUT e DELETE.
Apenas local pode criar outras contas com POST /api/usuarios. Envie um
JSON com login (3 a 40 letras minúsculas ASCII, números ou sublinhados)
e senha (12 a 128 caracteres). O login deve ser único. Cada conta começa
com histórico próprio. A senha das contas adicionais é armazenada como hash.

Use POST em http://127.0.0.1:8081/api/movimentacoes com Body → raw → JSON.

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
em caso de empate, pelo ID mais recente. Use GET /api/movimentacoes/{id} para consultar, PUT com o mesmo formato
do POST para substituir e DELETE para excluir (204). IDs inexistentes
ou de outra conta retornam 404.

Listagem e resumo aceitam inicio, fim (datas inclusivas) e categoria
exata sem diferenciar maiúsculas. Exemplo de consulta:

```http
GET /api/movimentacoes/resumo?inicio=2026-12-01&fim=2026-12-31&categoria=Transporte
```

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

## Planejamento financeiro

Use Basic Auth e, em todas as escritas, o cabeçalho `X-Carol-API: 1`.
No Postman, envie os corpos abaixo como JSON. Troque o mês, os valores e
a data de exemplo pelos desejados. Cada conta tem seu próprio planejamento.

| Método e caminho | Corpo ou uso |
| --- | --- |
| PUT /api/orcamentos/2026-12 | `{"valor":2000}` define ou substitui o teto de gastos |
| GET /api/orcamentos/2026-12 | Limite, despesas, disponível, dias e média |
| GET /api/despesas/categorias/2026-12 | Despesas por categoria, ignorando diferenças de caixa |
| POST /api/orcamentos/2026-12/simulacoes | `{"valor":300}` simula uma compra à vista sem gravar |
| POST /api/metas | `{"nome":"Viagem","alvo":10000,"prazo":"2027-10-01"}` |
| GET /api/metas | Todas as metas da conta |
| GET /api/metas/{id} | Valor acumulado, restante, percentual e aporte mensal |
| PUT /api/metas/{id}/contribuicoes/{chave} | `{"valor":100}` registra um aporte |

Use o id devolvido na criação da meta. Para cada novo aporte, gere uma chave
com `[guid]::NewGuid()` no PowerShell. Reutilize a mesma chave ao repetir
uma tentativa. Valor diferente na mesma chave ou acima do restante gera 409.

O disponível é o teto menos todas as despesas lançadas no mês, inclusive
eventuais datas futuras. A média inclui hoje em São Paulo e arredonda para
baixo em centavos. Fica em zero para meses encerrados ou orçamento esgotado.
Meses futuros usam todos os dias. Sem teto definido, consulta e simulação
retornam 404. A simulação só compara a compra com o teto mensal.

A meta é independente do orçamento. Contribuições registram dinheiro
reservado, sem gerar despesa ou transferência. O aporte mensal divide o
restante pelos meses de calendário incluindo o atual e o do prazo, com
arredondamento para cima. Metas vencidas aceitam aportes e mostram aporte
mensal nulo enquanto incompletas.

[Publicar o bot no servidor](SERVIDOR.md)

## Classificação e comparação

No Postman com a mesma autenticação, use GET
`/api/relatorios/mes?fim=2026-12-17&busca=Uber`. A busca opcional filtra
descrição ou categoria. Troque mes por dia ou semana para trocar a janela.
A comparação mensal usa o mês anterior até o dia equivalente.
POST e PUT de movimentações aceitam também `"pagamento":"PIX"` e
`"prioridade":"IMPORTANTE"`. Sem os campos, valem NAO_INFORMADO e REVISAR.
Veja [comandos e limites do Telegram](TELEGRAM.md) para as opções.

Com Ollama local e o modelo instalado, defina TESTE_OLLAMA com o nome do
modelo para incluir no Maven a consulta de integração real com dados fictícios.
Sem a variável, só essa verificação opcional é pulada.

## Cobertura do escopo inicial

| Requisito | Entrega e limites |
| --- | --- |
| RF01 Identidade | REST autenticado e vínculo explícito por ID do Telegram. Cadastro e vínculo pelo administrador. |
| RF02 Configuração | Menu Configurar com renda, teto, fixas, apelidos e lembrete. Ainda não há entrevista adaptativa nem saldos por conta. |
| RF03–04 Entradas e saídas | Lançamentos, edição e exclusão via REST, revisão pelo Telegram, forma e prioridade opcionais. |
| RF05 Lotes | Até oito itens, revisão e reversão. Para corrigir, cancele e reenvie. |
| RF06 Classificação | Preferência de prioridade por categoria no comando de gasto. Sem aprendizado automático de hábitos. |
| RF07 Orçamento | Teto mensal, média diária, tetos por categoria, pendências e renda projetada. |
| RF08 Pagamentos | Formas de pagamento, transferências próprias e parcelas com vencimento informado. Sem fechamento automático, limites de crédito ou conciliação bancária. |
| RF09–10 Consultas e relatórios | Busca, maior despesa, comparação de períodos e grupos. Só considera lançamentos cadastrados. |
| RF11 Metas | Prazo, percentual, aporte e saldo restante. |
| RF12 Simulações | À vista ou até 60 parcelas sem juros. A projeção depende do orçamento de cada mês. |
| RF13 Revisão | Lembrete semanal opcional pelo Telegram. |
| RF14 Dupla | Convite dirigido, aceite e aporte. Acesso restrito à meta compartilhada. |

A IA é opcional e local. Sem valor numérico, o modelo classifica a pergunta
em uma lista fechada e o Java só permite a ferramenta de consulta. Com valores,
pode sugerir um lote. O bot exige revisão para salvar. Se a interpretação não
for válida, use os comandos. O modelo pode errar a intenção e a categorização.

## Windows 11 • bot em segundo plano

O Agendador de Tarefas inicia o Java no login do usuário. O PC deve ficar
ligado, conectado, sem suspensão e com a sessão aberta. Pode bloquear a tela.
O bot fica indisponível antes do login ou após sair da conta.

1. Mantenha o projeto em uma pasta estável e privada. Pare iniciar.ps1 com
   Ctrl+C e qualquer execução no IntelliJ. Não use dois leitores do mesmo bot.
2. Na raiz do projeto, abra o Windows PowerShell com seu usuário e JDK 21.
3. Execute o instalador e informe a senha da API, o token no campo oculto
   e o ID pessoal obtido com /id. Se já houver duas contas, informe todos
   os vínculos como em [Telegram](TELEGRAM.md). Para usar IA, configure
   o Ollama para abrir no login e informe um modelo de ollama list.
   Enter sem modelo mantém os comandos e botões sem IA.

~~~powershell
.\windows.ps1 instalar
~~~

Após o aviso de API ativa, feche o terminal e envie /start, /mes e /ia.
Repita após reiniciar e entrar no Windows. A verificação HTTP 401 testa
a proteção da API local na porta 8081. A resposta do Telegram confirma o bot.

~~~powershell
.\windows.ps1 status
.\windows.ps1 parar
.\windows.ps1 iniciar
.\windows.ps1 instalar -Reconfigurar
.\windows.ps1 remover
~~~

Use um comando por vez. Para atualizar, repita instalar após o git pull.
O instalador compila e testa, para a tarefa anterior, copia dados para
backup e usa o H2 original da pasta do projeto. A tarefa CarolFinance-<SID>
usa a conta interativa sem elevação. Em falha com saída diferente de zero,
o Agendador tenta reiniciar até cinco vezes com intervalo de um minuto.
Se o cadastro for negado, confira as permissões do Agendador nessa conta.

O diretório %LOCALAPPDATA%\CarolFinance contém o JAR, iniciador, backups
e config.xml. No Windows o Export-Clixml protege a senha e o token com DPAPI
do usuário nesta máquina. Os vínculos, caminhos e modelo ficam legíveis.
Processos da mesma conta podem acessar os segredos. Não compartilhe essa
pasta. Os backups contêm dados financeiros sem criptografia própria.
Remover exclui a tarefa, o iniciador, o JAR e config.xml, mantendo dados e backups.

### Janela vazia no Windows Terminal

Atualize a branch e execute Ativar-Carol.cmd novamente. O instalador reutiliza
as credenciais salvas, recompila o iniciador com o compilador do .NET Framework 4
do Windows e troca a ação agendada. O iniciador usa o subsistema gráfico do
Windows para executar o PowerShell sem console. Aguarda a saída do processo
para que o Agendador continue detectando falhas. A janela do instalador pode
ser fechada após a confirmação da API. Valide com /start no Telegram e
confira a tarefa com `.\windows.ps1 status`.

### Ativar a IA após instalar o bot no Windows

Na raiz do projeto, execute no PowerShell:

~~~powershell
.\windows.ps1 ia
~~~

Se o Ollama estiver ausente, confirme a instalação pelo WinGet com S.
O comando baixa o qwen2.5:1.5b (cerca de 1 GB além do aplicativo), testa o
modelo em 127.0.0.1 e reinicia a tarefa com os vínculos e segredos salvos.
Deixe o Ollama habilitado na inicialização do Windows. Confira /ia no
Telegram. Perguntas podem ser interpretadas incorretamente. Revise os
lançamentos antes de confirmar. Para desligar a integração sem remover
o modelo, execute .\windows.ps1 sem-ia.

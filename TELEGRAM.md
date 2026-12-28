# Carol Finance no Telegram

O Spring Boot roda no seu computador com o banco local. Deixe o PC ligado
e conectado à internet durante o uso. Não há webhook, túnel ou servidor
público. O bot inicia somente se receber TELEGRAM_TOKEN. Use dados fictícios
nos testes. Conversas com bots passam pelo Telegram e não têm criptografia
de ponta a ponta. Não envie senhas, dados bancários ou cartões.

## Primeira execução no Windows

1. Pare a aplicação e copie a pasta dados para fora do repositório como backup.
   A V4 adiciona tabelas para o bot. Não abra duas instâncias no mesmo H2.
2. No Telegram, abra o [BotFather oficial](https://t.me/BotFather).
   Envie /newbot e escolha nome e identificador terminado em bot. Guarde
   o token em um gerenciador de senhas. Se vazar, revogue pelo BotFather.
3. No PowerShell da raiz, rode `.\iniciar.ps1`. Defina uma senha local
   de pelo menos 12 caracteres, cole o token no campo oculto e pressione
   Enter no ID e no modelo. Aguarde a inicialização. A API roda na porta 8081.
4. No privado do seu novo bot, envie /id. Ele devolve só seu número.
   Sem vínculo, a única mensagem atendida é /id. Não use o número do bot.
5. Pare com Ctrl+C. Rode `.\iniciar.ps1` novamente, informe o token e
   seu ID. Isso vincula seu Telegram à conta local, dona dos registros
   antigos. Deixe o modelo vazio para começar. Envie /start.
6. Toque em Gasto, envie 35 Uber e confira os dados antes de confirmar.
   Veja o Extrato e teste Desfazer lote na mensagem original. Confirme
   também no [resumo local](http://127.0.0.1:8081/api/movimentacoes/resumo).
   Os botões de mês usam o mês atual em São Paulo.

### Outra conta para a Carol

Cadastre uma conta própria via POST /api/usuarios conforme o README.
Cada pessoa obtém seu ID com /id. Verifique os IDs com os titulares.
Antes de iniciar, defina no PowerShell, trocando os exemplos pelos IDs reais:

```powershell
$env:TELEGRAM_CONTAS = '111111111=local,222222222=carol'
.\iniciar.ps1
```

O vínculo é uma autorização de acesso aos dados dessa conta. Para revogar,
pare o bot, remova o vínculo e reinicie. A senha da API não é usada pelo
Telegram. Não envie o token para o chat, logs, prints ou arquivos do Git.

## Mensagens de teste

| Envie | Resultado |
| --- | --- |
| /menu ou /start | Teclado com atalhos |
| Gastei 35,90 no Uber | Revisão de despesa |
| recebi 3000 Salário / Trabalho | Revisão de receita |
| gasto 50 Mercado; gasto 20 Lanche | Revisão de lote de até 8 itens |
| gasto 40 Farmácia / Saúde ontem | Categoria manual e data relativa |
| mes, semana, extrato ou categorias | Mês atual, sete dias, últimos dez ou despesas agrupadas |
| limite 2000 | Define ou substitui o orçamento do mês atual |
| orçamento | Disponível e média diária |
| simular 300 | Impacto no teto, sem criar despesa |
| meta 10000 2027-10-01 Viagem | Cria uma meta com data ISO futura |
| guardar 100 Viagem | Aporte na meta de nome único |
| metas | Progresso e aporte mensal |
| /cancelar | Cancela proposta em aberto |

Use um lançamento por linha ou separe com ponto e vírgula. Use vírgula
decimal em reais. Para corrigir antes de salvar, cancele e reenvie.
Cada proposta substitui a anterior e vale por dez minutos. Desfazer lote
exclui todos os lançamentos daquele envio em até dez minutos se nenhum
deles tiver mudado. Edições posteriores são feitas pela API REST.

## IA opcional

Instale o [Ollama](https://ollama.com/download/windows) no mesmo computador.
Use um modelo local com suporte a ferramentas. Uma opção de teste é
qwen3:4b, conforme memória disponível e licença. O download ocupa alguns
GB e a velocidade depende do hardware. Evite variantes de nuvem.
Com o Ollama aberto, rode:

```powershell
ollama pull qwen3:4b
ollama list
```

Reinicie o script e informe qwen3:4b no campo modelo. Teste
“Quanto sobrou neste mês?” e “Hoje paguei 18 reais de almoço”.
A interpretação usa Spring AI para descrever e chamar duas ferramentas
Java. A integração HTTP fala com /api/chat em 127.0.0.1:11434.
O modelo só recebe a mensagem atual e instruções de interpretação. Ele
pode selecionar uma consulta ou sugerir lançamentos para revisão.
O Java compara os valores propostos com os da mensagem e calcula os
totais. Revise sempre data, categoria e tipo. Perguntas ambíguas, números
por extenso ou vários números que não sejam valores podem exigir reformulação.
O bot mantém o contexto do último botão por dez minutos, sem memória
conversacional longa. Se o modelo falhar, use os exemplos do menu.

## Diagnóstico

- HTTP 401 no Telegram indica token inválido. HTTP 409 pode indicar outro
  processo em polling ou webhook ativo. Use um bot dedicado.
- Sem resposta, confira o chat privado, o vínculo, a existência do login e
  o terminal. O script pede novamente os segredos a cada sessão.
- Após falha de rede, confira o extrato antes de reenviar. A mesma entrega
  do Telegram não é gravada duas vezes. Uma nova mensagem é um novo pedido.
  A confirmação de entrega ao chat pode se perder caso o processo pare.
- Os testes usam um H2 isolado, servidores HTTP simulados e nenhuma conta
  real. Rode `.\mvnw.cmd clean verify`.

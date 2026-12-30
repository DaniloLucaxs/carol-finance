# Publicar pelo Windows em Ubuntu 24.04 com systemd

1. [Oracle Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm).
   Na região principal use uma VM.Standard.A1.Flex de 2 OCPUs e 8 GB, disco padrão,
   Ubuntu 24.04 ARM64, rede com saída HTTPS. Confira cotas restantes e estimativa zero.
   Se faltar capacidade, aguarde. Não ative recursos pagos. A Oracle pode recolher
   máquinas ociosas. Guarde a chave SSH fora do Git. Só precisa de entrada TCP 22
   do seu IP. Não abra 8081, 5432 ou 11434.
2. Pare o bot local com Ctrl+C para evitar dois leitores do Telegram. Faça backup
   de dados com o programa parado. O servidor começa com banco vazio. O script
   envia apenas JAR e instalador. Os lançamentos do PC ficam no PC.
3. Na raiz, com JDK 21, OpenSSH e a chave privada acessível só ao seu usuário,
   substitua o IP e o caminho. Confira a impressão digital do host antes de aceitar.

~~~powershell
.\publicar.ps1 -Servidor 192.0.2.10 -Chave "$HOME\.ssh\carol.key"
~~~

4. Digite no terminal SSH o token do BotFather, seu ID pessoal obtido com /id e
   uma nova senha da API. Deixe modelo em branco se o Ollama ainda não está na VM.
   O arquivo /etc/carol-finance/ambiente fica restrito ao root. Para trocar os
   valores ou incluir outro vínculo já cadastrado use sudoedit nesse arquivo
   e sudo systemctl restart carol-finance. Consulte [Telegram](TELEGRAM.md).
5. Teste /start e /mes, feche o terminal, repita. O serviço inicia no boot.
   No servidor use os comandos abaixo. O curl pede a senha local. Pelo Postman
   use um túnel SSH local para 127.0.0.1:8081 com Basic Auth e X-Carol-API igual a 1.

~~~sh
sudo systemctl status carol-finance
sudo journalctl -u carol-finance -n 50
curl -u local http://127.0.0.1:8081/api/movimentacoes/resumo
~~~

Para IA, instale [Ollama para Linux](https://docs.ollama.com/linux) na mesma VM,
somente no loopback. Rode `ollama pull qwen2.5:1.5b`, confira `ollama list`,
defina CAROL_MODELO=qwen2.5:1.5b e reinicie o serviço. Avalie latência e precisão
com dados fictícios. O modelo do Windows fica indisponível quando o PC desliga.

## Atualizações e recuperação

Rode publicar.ps1 de novo. Preserva configuração e H2 em /var/lib/carol-finance/dados.
Antes de trocar o JAR, o instalador para o serviço e copia JAR anterior e dados
para /var/backups/carol-finance em pasta UTC. Faça também cópias externas
criptografadas periódicas, inclusive antes de remover a VM. Não envie backups ao Git.
Para reverter, pare o serviço, guarde o estado atual à parte, restaure juntos
o JAR e dados da mesma cópia com cp -a nos caminhos originais e inicie o serviço.
Confirme o resumo. Restauração perde alterações posteriores à cópia.
O procedimento cobre H2. PostgreSQL exige backup próprio. Verifique espaço
das cópias e dos pacotes carol-* no diretório de ubuntu após as atualizações.

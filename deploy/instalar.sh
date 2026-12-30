#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
[[ $EUID -eq 0 ]] || { echo 'Execute com sudo.'; exit 1; }
java_version=$(/usr/bin/java -version 2>&1)
[[ $java_version == *'version "21.'* ]] || { echo 'Requer Java 21 em /usr/bin/java'; exit 1; }
jar=(target/carol-finance-*.jar)
[[ ${#jar[@]} == 1 && -f ${jar[0]} ]] || { echo 'Execute sh mvnw clean verify primeiro.'; exit 1; }
systemd-analyze verify "$PWD/deploy/carol-finance.service"
umask 077
cfg=/etc/carol-finance/ambiente
app=/opt/carol-finance
install -d -m 700 /etc/carol-finance /var/backups/carol-finance
install -d -m 755 "$app"
if [[ ! -f $cfg ]]; then
    read -rsp 'Token do BotFather: ' token
    echo
    [[ $token =~ ^[1-9][0-9]{0,17}:[a-zA-Z0-9_-]+$ ]] || { echo 'Token inválido'; exit 1; }
    read -rp 'Seu ID numérico pessoal no Telegram: ' id
    [[ $id =~ ^[1-9][0-9]{0,17}$ ]] || { echo 'ID inválido'; exit 1; }
    read -rsp 'Nova senha da API local (12+ caracteres, sem aspas simples): ' senha
    echo
    [[ ${#senha} -ge 12 && $senha != *"'"* && $senha != ' '* && $senha != *' ' ]] || exit 1
    read -rp 'Modelo já instalado no Ollama deste servidor (Enter para desativar): ' modelo
    [[ -z $modelo || $modelo =~ ^[a-zA-Z0-9.:/_-]+$ ]] || exit 1
    printf "TELEGRAM_TOKEN=%s\nTELEGRAM_CONTAS=%s=local\nCAROL_SENHA_LOCAL='%s'\nCAROL_MODELO=%s\n" \
        "$token" "$id" "$senha" "$modelo" > "$cfg.tmp"
    mv "$cfg.tmp" "$cfg"
    unset senha token
fi
install -m 644 "${jar[0]}" "$app/app.novo"
install -m 644 deploy/carol-finance.service /etc/systemd/system/
systemctl daemon-reload
systemctl stop carol-finance
backup=/var/backups/carol-finance/$(date -u +%Y%m%dT%H%M%SZ)
mkdir "$backup"
if [[ -f $app/app.jar ]]; then cp "$app/app.jar" "$backup/"; fi
if [[ -d /var/lib/carol-finance/dados ]]; then
    cp -a /var/lib/carol-finance/dados "$backup/"
fi
mv "$app/app.novo" "$app/app.jar"
systemctl enable --now carol-finance
for i in {1..90}; do
    if [[ $(curl --max-time 2 -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8081/api/movimentacoes) == 401 ]] &&
       systemctl is-active --quiet carol-finance; then
        echo 'API protegida ativa. Confirme /start e /mes no Telegram.'
        exit 0
    fi
    sleep 2
done
echo 'Confira sudo journalctl -u carol-finance -n 60. Backup em' "$backup"
exit 1

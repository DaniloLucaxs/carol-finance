# Execute na raiz do projeto com o IntelliJ parado.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
function Read-CarolSecret([string]$Prompt) {
    $s = Read-Host $Prompt -AsSecureString
    return [System.Net.NetworkCredential]::new('', $s).Password
}
$senhaAnterior = $env:CAROL_SENHA_LOCAL
$tokenAnterior = $env:TELEGRAM_TOKEN
$contasAnteriores = $env:TELEGRAM_CONTAS
$modeloAnterior = $env:CAROL_MODELO
try {
    if (!$env:CAROL_SENHA_LOCAL) {
        $env:CAROL_SENHA_LOCAL = Read-CarolSecret 'Defina a senha da API local (12 ou mais caracteres)'
    }
    if ($env:CAROL_SENHA_LOCAL.Trim().Length -lt 12) { throw 'Senha muito curta' }
    if (!$env:TELEGRAM_TOKEN) {
        $env:TELEGRAM_TOKEN = Read-CarolSecret 'Token do BotFather (Enter para usar apenas a API)'
    }
    if ($env:TELEGRAM_TOKEN -and !$env:TELEGRAM_CONTAS) {
        $idTelegram = Read-Host 'Seu ID numerico do Telegram (Enter para descobrir via /id)'
        if ($idTelegram) {
            if ($idTelegram -notmatch '^[1-9][0-9]{0,17}$') { throw 'ID invalido' }
            $env:TELEGRAM_CONTAS = "$idTelegram=local"
        } else {
            Write-Host 'Envie /id no privado do bot. Pare com Ctrl+C e execute novamente com o ID.'
        }
    }
    if (!$env:CAROL_MODELO) {
        $env:CAROL_MODELO = Read-Host 'Modelo local do Ollama (Enter para usar comandos e botoes)'
    }
    & .\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--server.port=8081'
} finally {
    $env:CAROL_SENHA_LOCAL = $senhaAnterior
    $env:TELEGRAM_TOKEN = $tokenAnterior
    $env:TELEGRAM_CONTAS = $contasAnteriores
    $env:CAROL_MODELO = $modeloAnterior
}

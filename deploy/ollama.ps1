function Test-CarolOllama {
    try {
        $r = Invoke-RestMethod -Uri 'http://127.0.0.1:11434/api/version' -TimeoutSec 3 -ErrorAction Stop
        return [bool]$r.version
    } catch { return $false }
}

function Initialize-CarolOllama {
    param([string]$Modelo)
    $api = 'http://127.0.0.1:11434/api'
    if (!(Test-CarolOllama)) {
        $app = Join-Path $env:LOCALAPPDATA 'Programs\Ollama\ollama app.exe'
        if (!(Test-Path -LiteralPath $app)) {
            if (Get-Command ollama.exe -ErrorAction SilentlyContinue) {
                throw 'Abra o aplicativo Ollama e execute novamente.'
            }
            if (!(Get-Command winget.exe -ErrorAction SilentlyContinue)) {
                throw 'Instale https://ollama.com/download/windows e execute novamente.'
            }
            if ((Read-Host 'Instalar Ollama via winget e baixar o modelo local (~1 GB)? [S/N]') -ne 'S') {
                throw 'Instalacao cancelada. Bot preservado.'
            }
            & winget.exe install --id Ollama.Ollama --exact --source winget
            if ($LASTEXITCODE -ne 0) { throw 'Confira a instalacao do Ollama e tente novamente.' }
        }
        if (!(Test-CarolOllama) -and (Test-Path -LiteralPath $app)) {
            Start-Process -FilePath $app
        }
        for ($i=0; $i -lt 20; $i++) {
            if (Test-CarolOllama) { break }
            Start-Sleep -Seconds 2
        }
        if (!(Test-CarolOllama)) { throw 'Abra o Ollama e execute novamente. O bot continua sem alteracoes.' }
    }
    $lista = Invoke-RestMethod -Uri "$api/tags" -TimeoutSec 10
    if ($lista.models.name -notcontains $Modelo) {
        Write-Host "Baixando $Modelo (~1 GB). Aguarde sem fechar a janela."
        $body = @{ model=$Modelo; stream=$false } | ConvertTo-Json
        $pull = Invoke-RestMethod -Uri "$api/pull" -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 3600
        if ($pull.status -ne 'success') { throw 'Falha ao baixar o modelo.' }
    }
    Write-Host 'Validando o modelo local com uma frase de teste...'
    $body = @{ model=$Modelo; stream=$false; messages=@(@{ role='user'; content='Diga oi' })
               options=@{num_predict=8;temperature=0} } | ConvertTo-Json -Depth 5
    $res = Invoke-RestMethod -Uri "$api/chat" -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 120
    if (!$res.done -or !$res.message.content) { throw 'Modelo sem resposta. Bot preservado.' }
}

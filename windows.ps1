param(
    [ValidateSet('instalar','iniciar','parar','status','remover','ia','sem-ia','carol','retomar-carol')]
    [string]$Acao = 'instalar',
    [switch]$Reconfigurar
)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Execute no Windows PowerShell.' }
$identidade = [Security.Principal.WindowsIdentity]::GetCurrent()
$nome = 'CarolFinance-' + $identidade.User.Value
$pasta = Join-Path $env:LOCALAPPDATA 'CarolFinance'
$cfg = Join-Path $pasta 'config.xml'
$jar = Join-Path $pasta 'carol.jar'
$launcher = Join-Path $pasta 'CarolFinanceLauncher.exe'
$script = Join-Path $pasta 'executar-windows.ps1'
$tarefa = Get-ScheduledTask -TaskName $nome -ErrorAction SilentlyContinue

function Test-CarolApi {
    try {
        $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8081/api/movimentacoes' -TimeoutSec 2
        return $false
    } catch {
        return ($null -ne $_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq 401)
    }
}
function Stop-CarolTarefa {
    if (!$tarefa) { return }
    Stop-ScheduledTask -TaskName $nome
    for ($i=0; $i -lt 30; $i++) {
        if ((Get-ScheduledTask -TaskName $nome).State -ne 'Running' -and !(Test-CarolApi)) { return }
        Start-Sleep -Seconds 1
    }
    throw 'A porta 8081 ainda esta ativa. Confira se o IntelliJ ou iniciar.ps1 esta rodando.'
}
function Start-CarolTarefa {
    Start-ScheduledTask -TaskName $nome
    for ($i=0; $i -lt 45; $i++) {
        Start-Sleep -Seconds 2
        if ((Get-ScheduledTask -TaskName $nome).State -eq 'Running' -and (Test-CarolApi)) {
            Write-Host 'API protegida ativa. Teste /start, /mes e /ia no Telegram. Pode fechar este terminal.'
            return
        }
    }
    throw 'API indisponivel. Confira .\windows.ps1 status e o Agendador de Tarefas.'
}
if (!$tarefa -and $Acao -notin @('instalar','remover')) { throw 'Execute .\windows.ps1 instalar primeiro.' }
switch ($Acao) {
    { $_ -in @('ia','sem-ia','carol','retomar-carol') } {
        $config = Import-Clixml -LiteralPath $cfg
        $vincular = $Acao -in @('carol','retomar-carol')
        if ($vincular) {
            $retomar = $Acao -eq 'retomar-carol'
            if (!$retomar -and ($tarefa.State -ne 'Running' -or !(Test-CarolApi))) {
                throw 'Inicie o bot antes com .\windows.ps1 iniciar'
            }
            . (Join-Path $PSScriptRoot 'deploy\carol.ps1')
            if (!(Add-CarolTelegram -Config $config -Retomar:$retomar)) { return }
        } elseif ($Acao -eq 'ia') {
            . (Join-Path $PSScriptRoot 'deploy\ollama.ps1')
            Initialize-CarolOllama -Modelo 'qwen2.5:1.5b'
            $config.Modelo = 'qwen2.5:1.5b'
        } else {
            $config.Modelo = ''
        }
        $temp = "$cfg.$([guid]::NewGuid()).tmp"
        $backup = "$temp.bak"
        try {
            $config | Export-Clixml -LiteralPath $temp
            if ($vincular) {
                # A conta ja foi criada. Preserve o vinculo mesmo se o Java
                # continuar ativo depois de parar a tarefa do Agendador.
                [IO.File]::Replace($temp,$cfg,$backup)
                Remove-Item -LiteralPath $backup -ErrorAction SilentlyContinue
                Write-Host 'Vinculo da Carol salvo.'
                if (!$retomar) {
                    try { Stop-CarolTarefa }
                    catch { Write-Warning 'A tarefa nao parou. Salve seu trabalho, reinicie o Windows e entre na sua conta.'; return }
                }
                if ((Get-ScheduledTask -TaskName $nome).State -eq 'Running' -or
                    (Get-NetTCPConnection -State Listen -LocalPort 8081 -ErrorAction SilentlyContinue)) {
                    Write-Warning 'Processo ainda ativo. Salve seu trabalho, reinicie o Windows e entre na sua conta.'
                    return
                }
                Start-CarolTarefa
                Write-Host 'Peca para a Carol enviar /start e /mes no privado do bot.'
                return
            }
            Stop-CarolTarefa
            try {
                [IO.File]::Replace($temp,$cfg,$backup)
                Start-CarolTarefa
            } catch {
                $erro = $_
                if (Test-Path -LiteralPath $backup) {
                    Stop-CarolTarefa
                    [IO.File]::Copy($backup,$cfg,$true)
                }
                Start-CarolTarefa
                throw $erro
            }
            Remove-Item -LiteralPath $backup -ErrorAction SilentlyContinue
        } finally {
            Remove-Item -LiteralPath $temp -ErrorAction SilentlyContinue
        }
        return
    }
    'status' {
        $tarefa | Select-Object TaskName,State
        Get-ScheduledTaskInfo -TaskName $nome | Select-Object LastRunTime,LastTaskResult
        Write-Host "API local protegida: $(Test-CarolApi)"
        return
    }
    'iniciar' { Start-CarolTarefa; return }
    'parar' { Stop-CarolTarefa; return }
    'remover' {
        if ($tarefa) {
            Stop-CarolTarefa
            Unregister-ScheduledTask -TaskName $nome -Confirm:$false
        }
        foreach ($item in @($cfg,$jar,$script,$launcher)) {
            if (Test-Path -LiteralPath $item) { Remove-Item -LiteralPath $item }
        }
        Write-Host 'Tarefa removida. Banco e backups preservados.'
        return
    }
}
if (!$env:JAVA_HOME) { throw 'Defina JAVA_HOME para o JDK 21.' }
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
if (!(Test-Path -LiteralPath $java) -or !(Select-String -LiteralPath (Join-Path $env:JAVA_HOME 'release') -Pattern '^JAVA_VERSION="21[."]' -Quiet)) {
    throw 'Confira o JDK 21 em JAVA_HOME.'
}
if (!$tarefa -and (Test-CarolApi)) { throw 'Pare a execucao manual com Ctrl+C ou Stop no IntelliJ.' }
Push-Location -LiteralPath $PSScriptRoot
try {
    & .\mvnw.cmd clean verify
    if ($LASTEXITCODE -ne 0) { throw 'Falha no build. A tarefa anterior foi preservada.' }
    $pacotes = @(Get-ChildItem -Path 'target\carol-finance-*.jar' -File)
    if ($pacotes.Count -ne 1) { throw 'Esperado um JAR.' }
} finally { Pop-Location }

New-Item -ItemType Directory -Force -Path $pasta | Out-Null
if ((Test-Path -LiteralPath $cfg) -and !$Reconfigurar) {
    $config = Import-Clixml -LiteralPath $cfg
    if ($config.Pasta -ne $PSScriptRoot) { throw 'Projeto mudou de pasta. Confira o banco e use -Reconfigurar.' }
    $config.Java = $java
} else {
    $senha = Read-Host 'Senha da API local (minimo 12 caracteres)' -AsSecureString
    if ($senha.Length -lt 12) { throw 'Senha muito curta.' }
    $token = Read-Host 'Token do BotFather' -AsSecureString
    if ([System.Net.NetworkCredential]::new('', $token).Password -notmatch '^[1-9][0-9]{0,17}:[A-Za-z0-9_-]+$') {
        throw 'Formato de token invalido.'
    }
    $contas = (Read-Host 'Seu ID pessoal do Telegram ou vinculos como 111=local,222=carol').Trim()
    if ($contas -match '^[1-9][0-9]{0,17}$') { $contas += '=local' }
    if ($contas -cnotmatch '^[1-9][0-9]{0,17}=[a-z0-9_]{3,40}(,[1-9][0-9]{0,17}=[a-z0-9_]{3,40})*$') {
        throw 'Confira o ID numerico ou os vinculos.'
    }
    $ids = @{}
    $logins = @{}
    foreach ($par in $contas.Split(',')) {
        $idPessoa, $login = $par.Split('=')
        if ($ids.ContainsKey($idPessoa) -or $logins.ContainsKey($login)) { throw 'Vinculo duplicado.' }
        $ids[$idPessoa] = $true
        $logins[$login] = $true
    }
    $modelo = (Read-Host 'Modelo local ja instalado no Ollama (Enter para desativar IA)').Trim()
    if ($modelo -and ($modelo -notmatch '^[a-z0-9.:/_-]+$' -or $modelo -match 'cloud$')) { throw 'Use um modelo local.' }
    $config = [pscustomobject]@{Pasta=$PSScriptRoot; Java=$java; Senha=$senha; Token=$token; Contas=$contas; Modelo=$modelo}
}
# Compile antes de interromper a tarefa existente. O Windows Terminal pode
# abrir uma janela vazia quando powershell.exe e iniciado diretamente.
$compilador = Join-Path $env:SystemRoot 'Microsoft.NET\Framework\v4.0.30319\csc.exe'
if (!(Test-Path -LiteralPath $compilador)) { throw 'Compilador do .NET Framework 4 ausente.' }
$novo = Join-Path $PSScriptRoot 'target\CarolFinanceLauncher.exe'
$fonte = Join-Path $PSScriptRoot 'deploy\CarolFinanceLauncher.cs'
& $compilador /nologo /target:winexe /optimize+ "/out:$novo" $fonte
if ($LASTEXITCODE -ne 0) { throw 'Falha ao compilar o iniciador. A tarefa foi preservada.' }
$acaoTask = New-ScheduledTaskAction -Execute $launcher -WorkingDirectory $pasta
$gatilho = New-ScheduledTaskTrigger -AtLogOn -User $identidade.Name
$usuario = New-ScheduledTaskPrincipal -UserId $identidade.Name -LogonType Interactive -RunLevel Limited
$opcoes = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -MultipleInstances IgnoreNew -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 5 -RestartInterval (New-TimeSpan -Minutes 1)
Stop-CarolTarefa
if (Get-NetTCPConnection -State Listen -LocalPort 8081 -ErrorAction SilentlyContinue) { throw 'Porta 8081 ocupada. Pare a outra instancia.' }
$dados = Join-Path $PSScriptRoot 'dados'
if (Test-Path -LiteralPath $dados) {
    $backup = Join-Path $pasta ('backup-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
    Copy-Item -LiteralPath $dados -Destination $backup -Recurse
}
Copy-Item -LiteralPath $novo -Destination $launcher -Force
$config | Export-Clixml -LiteralPath $cfg
Copy-Item -LiteralPath $pacotes[0].FullName -Destination $jar -Force
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'deploy\executar-windows.ps1') -Destination $script -Force
Register-ScheduledTask -TaskName $nome -Action $acaoTask -Trigger $gatilho -Principal $usuario -Settings $opcoes -Force | Out-Null
Start-CarolTarefa

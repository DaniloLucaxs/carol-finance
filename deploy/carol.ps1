function Add-CarolTelegram {
    param($Config, [switch]$Retomar)
    Write-Warning "Somente testes com valores ficticios. O administrador do PC pode ler o banco. Avise a Carol antes de continuar."
    $idCarol = (Read-Host 'ID numerico que o @CarolFinanceBot devolveu a Carol com /id (nunca o codigo de login)').Trim()
    if ($idCarol -notmatch '^[1-9][0-9]{6,14}$') {
        throw 'Confira o ID pessoal no chat do bot. Nao use codigo de login ou telefone.'
    }
    foreach ($par in $Config.Contas.Split(',')) {
        $numero, $login = $par.Trim().Split('=')
        if ($login -eq 'carol' -and $numero -eq $idCarol) {
            Write-Host 'Vinculo ja salvo. Se o bot nao responder, reinicie o Windows e entre na sua conta.'
            return $false
        }
        if ($numero -eq $idCarol -or $login -eq 'carol') {
            throw 'ID ou conta ja vinculados. Nenhum acesso foi alterado.'
        }
    }
    if ($Retomar) {
        Write-Warning 'Use somente se o cadastro de carol foi interrompido depois de criar a conta. O ID informado tera acesso aos dados dessa conta.'
        if ((Read-Host "Vincular a conta carol ja criada ao ID $idCarol para testes? [S/N]") -ne 'S') { return $false }
        $Config.Contas += ",$idCarol=carol"
        return $true
    }
    if ((Read-Host "Autorizar apenas para testes o ID $idCarol para a conta separada carol? [S/N]") -ne 'S') { return $false }
    $base = 'http://127.0.0.1:8081/api'
    $senha = [System.Net.NetworkCredential]::new('', $Config.Senha).Password
    $auth = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("local:$senha"))
    $headers = @{Authorization="Basic $auth"; 'X-Carol-API'='1'}
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $body = @{login='carol';senha=[Convert]::ToBase64String($bytes)} | ConvertTo-Json -Compress
    try {
        $r = Invoke-WebRequest -UseBasicParsing -Uri "$base/usuarios" -Method Post -Headers $headers -Body $body -ContentType 'application/json' -MaximumRedirection 0 -TimeoutSec 15 -ErrorAction Stop
    } catch {
        if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq 409) {
            throw 'A conta carol ja existe. Acesso preservado. Confira os vinculos antes de continuar.'
        }
        throw 'Nao foi possivel confirmar o cadastro pela API local. Confira o status do bot.'
    }
    if ([int]$r.StatusCode -ne 201) { throw 'Cadastro nao confirmado.' }
    $Config.Contas += ",$idCarol=carol"
    return $true
}

$ErrorActionPreference = 'Stop'
$processo = $null
try {
    $c = Import-Clixml -LiteralPath (Join-Path $PSScriptRoot 'config.xml')
    $jar = Join-Path $PSScriptRoot 'carol.jar'
    if (!(Test-Path -LiteralPath $c.Pasta -PathType Container)) { throw 'Projeto ausente' }
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = $c.Java
    $info.WorkingDirectory = $c.Pasta
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.Arguments = '-Xmx512m -jar "' + $jar + '" --spring.profiles.active=local --server.address=127.0.0.1 --server.port=8081'
    $info.EnvironmentVariables['CAROL_SENHA_LOCAL'] = [System.Net.NetworkCredential]::new('', $c.Senha).Password
    $info.EnvironmentVariables['TELEGRAM_TOKEN'] = [System.Net.NetworkCredential]::new('', $c.Token).Password
    $info.EnvironmentVariables['TELEGRAM_CONTAS'] = $c.Contas
    $info.EnvironmentVariables['CAROL_MODELO'] = $c.Modelo
    $processo = [System.Diagnostics.Process]::Start($info)
    $processo.WaitForExit()
    exit $processo.ExitCode
} catch {
    # Nunca registrar a configuracao, as mensagens ou a excecao com os segredos.
    exit 1
} finally {
    if ($processo) { $processo.Dispose() }
}

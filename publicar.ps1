param(
    [Parameter(Mandatory=$true)][ValidatePattern('^[a-zA-Z0-9][a-zA-Z0-9.-]+$')][string]$Servidor,
    [Parameter(Mandatory=$true)][string]$Chave
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$destino = "ubuntu@$Servidor"
$arquivo = (Resolve-Path -LiteralPath $Chave).Path
& .\mvnw.cmd clean verify
if ($LASTEXITCODE -ne 0) { throw 'Build falhou' }
$jar = @(Get-ChildItem -Path 'target/carol-finance-*.jar')
if ($jar.Count -ne 1) { throw 'Esperado um JAR' }
$pacote = "carol-" + [guid]::NewGuid().ToString('N')
& ssh -i $arquivo $destino "umask 077 && mkdir -p $pacote/target $pacote/deploy"
if ($LASTEXITCODE -ne 0) { throw 'Falha no SSH' }
& scp -i $arquivo $jar[0].FullName "${destino}:$pacote/target/"
if ($LASTEXITCODE -ne 0) { throw 'Falha no envio do JAR' }
& scp -i $arquivo deploy/instalar.sh deploy/carol-finance.service "${destino}:$pacote/deploy/"
if ($LASTEXITCODE -ne 0) { throw 'Falha no envio do instalador' }
& ssh -t -i $arquivo $destino "cd $pacote && sudo apt-get update && sudo apt-get install -y openjdk-21-jre-headless curl && sudo bash deploy/instalar.sh"
if ($LASTEXITCODE -ne 0) { throw 'Confira a saída da instalação' }

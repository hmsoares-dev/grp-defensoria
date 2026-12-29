# Recupera o banco do GRP a partir de uma cópia de segurança (usado por recuperar-copia.cmd).
# Monta a cópia num banco novo e só depois troca os nomes: se algo falhar, o banco em uso continua como estava.
# O banco anterior fica guardado como grp_antes_<data>.
param(
  [string]$Pasta = (Join-Path $PSScriptRoot '..\..\grp-backups'),
  [string]$Arquivo = '',
  # Sem perguntas (para testes)
  [switch]$Confirmado
)
$compose = @('compose', '-f', (Join-Path $PSScriptRoot 'docker-compose.yml'))

function Parar([string]$mensagem) {
  Write-Host ''
  Write-Host $mensagem -ForegroundColor Red
  exit 1
}
function Banco([string]$sql) {
  docker @compose exec -T postgres psql -v ON_ERROR_STOP=1 -U grp -d postgres -q -c $sql
  if ($LASTEXITCODE -ne 0) { throw "O banco recusou: $sql" }
}

docker info *> $null
if ($LASTEXITCODE -ne 0) { Parar 'O Docker não está aberto. Abra o GRP pelo atalho "Iniciar GRP" e tente de novo.' }

if (-not $Arquivo) {
  $copias = @(Get-ChildItem -Path $Pasta -Filter '*.dump' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 30)
  if ($copias.Count -eq 0) {
    Write-Host "Nenhuma cópia em $Pasta."
    $Pasta = Read-Host 'Cole aqui o caminho da pasta das cópias'
    $copias = @(Get-ChildItem -LiteralPath $Pasta -Filter '*.dump' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 30)
    if ($copias.Count -eq 0) { Parar 'Nenhuma cópia nessa pasta. Nada mudou.' }
  }
  Write-Host 'Cópias, da mais nova para a mais antiga:'
  for ($i = 0; $i -lt $copias.Count; $i++) {
    Write-Host ('{0,3}  {1:dd/MM/yyyy HH:mm}  {2}' -f ($i + 1), $copias[$i].LastWriteTime, $copias[$i].Name)
  }
  $n = 0
  if (-not [int]::TryParse((Read-Host 'Digite o número da cópia'), [ref]$n) -or $n -lt 1 -or $n -gt $copias.Count) { Parar 'Número inválido. Nada mudou.' }
  $Arquivo = $copias[$n - 1].FullName
}
if (-not (Test-Path -LiteralPath $Arquivo)) { Parar "Não encontrei o arquivo $Arquivo. Nada mudou." }

if (-not $Confirmado) {
  Write-Host ''
  Write-Host "O GRP vai voltar a ficar como estava em $((Get-Item -LiteralPath $Arquivo).LastWriteTime.ToString('dd/MM/yyyy HH:mm'))."
  Write-Host 'O que foi lançado depois disso deixa de aparecer.'
  if ((Read-Host 'Para continuar, digite RECUPERAR') -cne 'RECUPERAR') { Parar 'Cancelado. Nada mudou.' }
}

docker @compose up -d postgres
if ($LASTEXITCODE -ne 0) { Parar 'O banco de dados não subiu. Nada mudou.' }
$pronto = $false
for ($i = 0; $i -lt 60 -and -not $pronto; $i++) {
  docker @compose exec -T postgres pg_isready -q -h 127.0.0.1 -U grp
  $pronto = $LASTEXITCODE -eq 0
  if (-not $pronto) { Start-Sleep -Seconds 1 }
}
if (-not $pronto) { Parar 'O banco de dados não respondeu. Nada mudou.' }

$anterior = 'grp_antes_' + (Get-Date -Format 'yyyyMMddHHmmss')
try {
  Write-Host 'Lendo a cópia...'
  docker @compose cp $Arquivo postgres:/tmp/recuperar.dump
  if ($LASTEXITCODE -ne 0) { throw 'Não foi possível ler o arquivo da cópia.' }
  Banco 'DROP DATABASE IF EXISTS grp_recuperado'
  Banco 'CREATE DATABASE grp_recuperado TEMPLATE template0'
  docker @compose exec -T postgres pg_restore --exit-on-error -U grp -d grp_recuperado /tmp/recuperar.dump
  if ($LASTEXITCODE -ne 0) { throw 'A cópia não pôde ser lida até o fim.' }
} catch {
  docker @compose exec -T postgres rm -f /tmp/recuperar.dump
  Parar "$($_.Exception.Message) Os dados do GRP não mudaram."
}
docker @compose exec -T postgres rm -f /tmp/recuperar.dump

# Desliga só o backend do GRP, para ninguém gravar durante a troca
if (Get-Command Get-NetTCPConnection -ErrorAction SilentlyContinue) {
  Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | ForEach-Object {
    if ((Get-Process -Id $_.OwningProcess -ErrorAction SilentlyContinue).ProcessName -eq 'java') { Stop-Process -Id $_.OwningProcess -Force }
  }
}
try {
  # Os dois nomes trocam juntos, ou nenhum troca
  $troca = "ALTER DATABASE grp RENAME TO $anterior; ALTER DATABASE grp_recuperado RENAME TO grp;"
  Banco "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = 'grp'"
  Banco $troca
} catch {
  Parar "$($_.Exception.Message) Os dados do GRP não mudaram. Desligue o GRP com parar-grp.cmd e tente de novo."
}
Write-Host ''
Write-Host 'Dados recuperados. Abra o GRP pelo atalho "Iniciar GRP".' -ForegroundColor Green
Write-Host "Os dados de antes ficaram guardados no banco com o nome $anterior."

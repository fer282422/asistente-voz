# Sube el código a la cuenta personal de GitHub y publica versiones para el celular.
# No sube ni publica nada sin preguntar antes. Se puede ejecutar varias veces.

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue' # sin esto las descargas van muy lentas
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

$proyecto = $PSScriptRoot
$nombre = 'asistente-voz'
$programas = Join-Path $env:LOCALAPPDATA 'Programs'
$temporal = Join-Path ([IO.Path]::GetTempPath()) ('asistente-voz-' + [guid]::NewGuid())

# La sesión se guarda aparte, para no tocar otra cuenta de GitHub que ya haya en el PC.
$env:GH_CONFIG_DIR = Join-Path $env:LOCALAPPDATA 'AsistenteVoz\github'
$env:GH_PROMPT_DISABLED = '1'
$env:GH_TOKEN = $null
$env:GITHUB_TOKEN = $null

function Paso($texto) { Write-Host "`n== $texto" -ForegroundColor Cyan }

function Confirmar($pregunta) {
    do { $respuesta = (Read-Host "$pregunta (s/n)").Trim() } until ($respuesta -match '^(s|si|sí|n|no)$')
    return $respuesta -match '^s'
}

# Ejecuta un programa y se detiene si falla.
function Ejecutar([scriptblock]$orden, $fallo) {
    & $orden
    if ($LASTEXITCODE -ne 0) { throw $fallo }
}

# Devuelve lo que contesta un programa, o nada si falla.
function Consultar([scriptblock]$orden) {
    $ErrorActionPreference = 'Continue'
    $salida = & $orden 2>$null
    if ($LASTEXITCODE -eq 0) { return $salida }
}

function Buscar-Programa($programa, $carpeta, $repositorio, $archivo) {
    $instalado = Get-Command $programa -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($instalado) { return $instalado.Source }

    $destino = Join-Path $programas $carpeta
    if (-not (Test-Path $destino)) {
        Write-Host "Descargando $carpeta..."
        $version = Invoke-RestMethod -UseBasicParsing -Uri "https://api.github.com/repos/$repositorio/releases/latest"
        $descarga = $version.assets | Where-Object { $_.name -match $archivo } | Select-Object -First 1
        if (-not $descarga) { throw "No encontré la descarga de $carpeta." }
        New-Item -ItemType Directory -Force $temporal, $programas | Out-Null
        $zip = Join-Path $temporal "$carpeta.zip"
        Invoke-WebRequest -UseBasicParsing -Uri $descarga.browser_download_url -OutFile $zip
        if ("sha256:$((Get-FileHash $zip -Algorithm SHA256).Hash)" -ne $descarga.digest) {
            throw "La descarga de $carpeta llegó dañada. Vuelve a abrir PUBLICAR.cmd."
        }
        $extraido = Join-Path $temporal $carpeta
        Expand-Archive $zip $extraido
        Move-Item $extraido $destino
    }
    $ruta = Get-ChildItem $destino -Recurse -Filter "$programa.exe" | Sort-Object { $_.FullName.Length } | Select-Object -First 1
    if (-not $ruta) { throw "La carpeta $destino está incompleta. Bórrala y vuelve a abrir PUBLICAR.cmd." }
    return $ruta.FullName
}

function Entrar-EnGitHub {
    $cuenta = Consultar { & $gh api user }
    if (-not $cuenta) {
        $pagina = 'https://github.com/login/device'
        Write-Host 'Voy a abrir GitHub en tu navegador.'
        Write-Host '  1. Comprueba que sale tu cuenta PERSONAL. Si sale la del trabajo, cámbiala antes de seguir.'
        Write-Host '  2. Escribe el código que aparece aquí abajo.'
        Write-Host '  3. Pulsa Authorize y vuelve a esta ventana.'
        try { Start-Process $pagina } catch { Write-Host "Abre tú esta página: $pagina" }
        # Con --insecure-storage la sesión queda en la carpeta de arriba. El almacén de
        # Windows es común para todo el PC y cambiaría la cuenta que ya tengas en gh.
        Ejecutar { & $gh auth login --hostname github.com --git-protocol https --web --insecure-storage } 'No se pudo entrar en GitHub.'
        $cuenta = Consultar { & $gh api user }
        if (-not $cuenta) { throw 'No se pudo leer tu cuenta de GitHub. Revisa tu conexión.' }
    }
    return ($cuenta -join "`n") | ConvertFrom-Json
}

function Comprobar-Cuenta($cuenta) {
    Write-Host "Cuenta de GitHub: $($cuenta.login)" -ForegroundColor Yellow
    $origen = Consultar { & $git -C $proyecto config --local --get remote.origin.url }
    if ($origen -eq $direccion) { return }
    if ($origen) { throw "Esta carpeta ya está vinculada a $origen. No cambio nada." }
    if (-not (Confirmar "¿$($cuenta.login) es tu cuenta PERSONAL?")) {
        Consultar { & $gh auth logout --hostname github.com --user $cuenta.login } | Out-Null
        throw 'He cerrado esa sesión. Abre PUBLICAR.cmd otra vez y entra con la personal.'
    }
}

function Preparar-Carpeta($cuenta) {
    if (-not (Test-Path (Join-Path $proyecto '.git'))) {
        Ejecutar { & $git -C $proyecto init --quiet } 'No se pudo crear el repositorio en la carpeta.'
        Ejecutar { & $git -C $proyecto symbolic-ref HEAD refs/heads/main } 'No se pudo crear el repositorio en la carpeta.'
    }
    # Solo para esta carpeta: el correo privado de GitHub y sin la firma del trabajo.
    Ejecutar { & $git -C $proyecto config --local user.name $cuenta.login } 'No se pudo configurar git.'
    Ejecutar { & $git -C $proyecto config --local user.email "$($cuenta.id)+$($cuenta.login)@users.noreply.github.com" } 'No se pudo configurar git.'
    Ejecutar { & $git -C $proyecto config --local commit.gpgsign false } 'No se pudo configurar git.'

    # Así la app sabe de dónde bajar sus versiones nuevas.
    $ajustes = Join-Path $proyecto 'gradle.properties'
    $texto = [IO.File]::ReadAllText($ajustes)
    $nuevo = $texto -replace '(?m)^repositorio=[^\r\n]*', "repositorio=$repositorio"
    if ($nuevo -ne $texto) { [IO.File]::WriteAllText($ajustes, $nuevo) }
}

function Revisar-Privado {
    $archivos = @(& $git -C $proyecto ls-files)
    $prohibidos = @($archivos | Where-Object {
        $_ -match '(^|/)(CLAUDE|AGENTS|POR_HACER|PROGRESO)\.md$|\.(jks|keystore|p12|pem|key)$|(^|/)(\.env|local\.properties)'
    })
    if ($prohibidos) { throw "Estos archivos son privados y no deben subirse: $($prohibidos -join ', ')" }

    $datos = @($env:USERNAME, (Consultar { & $git config --global --get user.email })) | Where-Object { $_ }
    foreach ($dato in $datos) {
        $donde = @(Consultar { & $git -C $proyecto grep --cached -l -i -w -F -e $dato })
        if ($donde) { Write-Host "OJO: ""$dato"" aparece en: $($donde -join ', ')" -ForegroundColor Red }
    }
}

function Subir-Codigo {
    Ejecutar { & $git -C $proyecto add --all } 'No se pudieron preparar los archivos.'
    Revisar-Privado
    $cambios = @(& $git -C $proyecto diff --cached --name-only)
    if ($cambios) {
        Write-Host 'Esto quedará PÚBLICO en internet, a la vista de cualquiera:' -ForegroundColor Yellow
        $cambios | ForEach-Object { Write-Host "  $_" }
        if (-not (Confirmar "¿Lo subo a github.com/$repositorio ?")) { throw 'No he subido nada.' }
        Ejecutar { & $git -C $proyecto commit --quiet -m "Versión $versionNombre" } 'No se pudo guardar el cambio.'
    }

    $remoto = Consultar { & $gh repo view $repositorio --json 'visibility,isEmpty' }
    $vinculado = Consultar { & $git -C $proyecto config --local --get remote.origin.url }
    if (-not $remoto) {
        Ejecutar { & $gh repo create $repositorio --public --description 'Controla videos y música con la voz en Android' } 'No se pudo crear el repositorio en GitHub.'
    } else {
        $remoto = $remoto | ConvertFrom-Json
        if ($remoto.visibility -ne 'PUBLIC') { throw "github.com/$repositorio es privado. Hazlo público en GitHub y vuelve a intentarlo." }
        if (-not $vinculado -and -not $remoto.isEmpty) { throw "github.com/$repositorio ya existe y tiene archivos. No lo toco." }
    }
    if (-not $vinculado) { Ejecutar { & $git -C $proyecto remote add origin $direccion } 'No se pudo vincular la carpeta.' }

    # Usa esta sesión y no las contraseñas de GitHub que Windows tenga guardadas.
    $sesion = "credential.helper=!'$($gh -replace '\\', '/')' auth git-credential"
    Ejecutar { & $git -C $proyecto -c 'credential.helper=' -c $sesion push --quiet --set-upstream origin main } 'No se pudo subir el código a GitHub.'
    Write-Host "Código subido: https://github.com/$repositorio" -ForegroundColor Green
}

function Publicar-Version {
    $etiqueta = "v$versionNumero"
    $publicadas = Consultar { & $gh api "repos/$repositorio/releases" --jq '.[].tag_name' }
    if ($LASTEXITCODE -ne 0) { throw 'No pude ver las versiones publicadas. Revisa tu conexión.' }
    if (@($publicadas) -contains $etiqueta) {
        Write-Host "La versión $versionNombre ya está publicada. Para mandar otra al celular, pide que suban el número de versión."
        return
    }
    if (-not (Confirmar "¿Publico la versión $versionNombre para tu celular?")) {
        Write-Host 'No he publicado ninguna versión.'
        return
    }
    $jdk = Join-Path $programas 'Temurin-JDK-17'
    if (-not $env:JAVA_HOME -and (Test-Path $jdk)) { $env:JAVA_HOME = $jdk }
    $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    if (-not $env:ANDROID_HOME -and (Test-Path $sdk)) { $env:ANDROID_HOME = $sdk }

    $gradle = Join-Path $proyecto 'gradlew.bat'
    Ejecutar { & $gradle -p $proyecto testDebugUnitTest assembleRelease } 'La app no compiló o falló una prueba. No he publicado nada. Manda una captura.'
    $salida = Join-Path $proyecto 'app\build\outputs\apk\release'
    $apk = Join-Path $salida 'asistente-voz.apk'
    Copy-Item (Join-Path $salida 'app-release.apk') $apk -Force
    Ejecutar { & $gh release create $etiqueta $apk --repo $repositorio --target main --title "Versión $versionNombre" --notes "Versión $versionNombre" } 'No se pudo publicar la versión.'
    Write-Host "Versión $versionNombre publicada. El celular la ofrecerá al abrir la app." -ForegroundColor Green
}

try {
    $configuracion = [IO.File]::ReadAllText((Join-Path $proyecto 'app\build.gradle.kts'))
    $versionNumero = [regex]::Match($configuracion, 'versionCode = (\d+)').Groups[1].Value
    $versionNombre = [regex]::Match($configuracion, 'versionName = "([^"]+)"').Groups[1].Value
    if (-not $versionNumero -or -not $versionNombre) { throw 'No encontré el número de versión de la app.' }

    Paso '1 de 4: Herramientas'
    $git = Buscar-Programa 'git' 'MinGit' 'git-for-windows/git' '^MinGit-[\d.]+-64-bit\.zip$'
    $gh = Buscar-Programa 'gh' 'GitHub-CLI' 'cli/cli' '^gh_[\d.]+_windows_amd64\.zip$'
    Write-Host 'Listo.'

    Paso '2 de 4: Tu cuenta'
    $cuenta = Entrar-EnGitHub
    $repositorio = "$($cuenta.login)/$nombre"
    $direccion = "https://github.com/$repositorio.git"
    Comprobar-Cuenta $cuenta
    Preparar-Carpeta $cuenta

    Paso '3 de 4: Subir el código';     Subir-Codigo
    Paso '4 de 4: Publicar la versión'; Publicar-Version
} catch {
    Write-Host "`nERROR: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
} finally {
    if (Test-Path $temporal) { Remove-Item $temporal -Recurse -Force -ErrorAction SilentlyContinue }
}

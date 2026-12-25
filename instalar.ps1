# Instala lo necesario para compilar la app (sin permisos de administrador),
# la compila y la instala en el celular si está conectado.
# Se puede ejecutar varias veces: solo descarga lo que falte.

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue' # sin esto las descargas van muy lentas
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

$proyecto = $PSScriptRoot
$temporal = Join-Path ([IO.Path]::GetTempPath()) ('asistente-voz-' + [guid]::NewGuid())

function Paso($texto) { Write-Host "`n== $texto" -ForegroundColor Cyan }

function Descargar($url, $destino, $algoritmo, $huella) {
    Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $destino
    if ((Get-FileHash $destino -Algorithm $algoritmo).Hash -ne $huella) {
        throw "La descarga de $url llegó dañada. Vuelve a ejecutar el instalador."
    }
}

# Guarda la variable para otras ventanas, sin cambiar una que ya exista.
function Guardar-Variable($nombre, $valor) {
    if (-not [Environment]::GetEnvironmentVariable($nombre, 'User') -and
        -not [Environment]::GetEnvironmentVariable($nombre, 'Machine')) {
        [Environment]::SetEnvironmentVariable($nombre, $valor, 'User')
    }
}

function Instalar-Jdk {
    $jdk = Join-Path $env:LOCALAPPDATA 'Programs\Temurin-JDK-17'
    if (-not (Test-Path (Join-Path $jdk 'bin\java.exe'))) {
        Write-Host 'Descargando JDK 17 (unos 200 MB)...'
        $api = 'https://api.adoptium.net/v3/assets/latest/17/hotspot?os=windows&architecture=x64&image_type=jdk'
        $paquete = @(Invoke-RestMethod -UseBasicParsing -Uri $api)[0].binary.package
        $zip = Join-Path $temporal 'jdk.zip'
        Descargar $paquete.link $zip 'SHA256' $paquete.checksum
        $extraido = Join-Path $temporal 'jdk'
        Expand-Archive $zip $extraido
        New-Item -ItemType Directory -Force (Split-Path $jdk) | Out-Null
        if (Test-Path $jdk) { throw "La carpeta $jdk existe pero está incompleta. Bórrala y vuelve a ejecutar el instalador." }
        Move-Item (Get-ChildItem $extraido -Directory | Select-Object -First 1).FullName $jdk
    }
    $env:JAVA_HOME = $jdk
    Guardar-Variable 'JAVA_HOME' $jdk
    Write-Host "Listo: $jdk"
}

function Instalar-Sdk {
    $sdk = $env:ANDROID_HOME
    if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    $herramientas = Join-Path $sdk 'cmdline-tools\latest'
    $sdkmanager = Join-Path $herramientas 'bin\sdkmanager.bat'
    if (-not (Test-Path $sdkmanager)) {
        Write-Host 'Descargando las herramientas del SDK de Android...'
        $base = 'https://dl.google.com/android/repository/'
        $indice = Join-Path $temporal 'repositorio.xml'
        Invoke-WebRequest -UseBasicParsing -Uri ($base + 'repository2-3.xml') -OutFile $indice
        $xml = New-Object Xml.XmlDocument
        $xml.Load($indice)
        $archivo = $xml.SelectSingleNode("//remotePackage[@path='cmdline-tools;latest'][channelRef/@ref='channel-0']/archives/archive[host-os='windows']/complete")
        if (-not $archivo) { throw 'No encontré las herramientas del SDK en el servidor de Google.' }
        $zip = Join-Path $temporal 'sdk.zip'
        Descargar ($base + $archivo.url) $zip 'SHA1' $archivo.SelectSingleNode('checksum').InnerText
        $extraido = Join-Path $temporal 'sdk'
        Expand-Archive $zip $extraido
        New-Item -ItemType Directory -Force (Split-Path $herramientas) | Out-Null
        if (Test-Path $herramientas) { throw "La carpeta $herramientas existe pero está incompleta. Bórrala y vuelve a ejecutar el instalador." }
        Move-Item (Join-Path $extraido 'cmdline-tools') $herramientas
    }
    $env:ANDROID_HOME = $sdk
    Guardar-Variable 'ANDROID_HOME' $sdk

    $partes = 'platform-tools\adb.exe', 'platforms\android-36\android.jar', 'build-tools\36.0.0\aapt2.exe'
    $faltan = @($partes | Where-Object { -not (Test-Path (Join-Path $sdk $_)) })
    if ($faltan) {
        Write-Host 'Instalar el SDK implica aceptar su licencia: https://developer.android.com/studio/terms' -ForegroundColor Yellow
        # Con "/" y no con ";": un .bat parte en dos los argumentos que llevan ";".
        & $sdkmanager 'platform-tools' 'platforms/android-36' 'build-tools/36.0.0'
        $faltan = @($partes | Where-Object { -not (Test-Path (Join-Path $sdk $_)) })
        if ($faltan) { throw "Falta instalar del SDK: $($faltan -join ', ')" }
    }
    Write-Host "Listo: $sdk"
}

function Compilar-App {
    $gradle = Join-Path $proyecto 'gradlew.bat'
    & $gradle -p $proyecto assembleDebug
    if ($LASTEXITCODE -ne 0) { throw 'La app no compiló. Manda una captura de lo que sale arriba.' }
}

function Instalar-EnCelular {
    # adb escribe sus avisos en el canal de errores; sin esto, PowerShell los trata como fallos.
    $ErrorActionPreference = 'Continue'
    $adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
    $apk = Join-Path $proyecto 'app\build\outputs\apk\debug\app-debug.apk'
    $conectados = @(& $adb devices | Where-Object { $_ -match "`tdevice$" } | ForEach-Object { ($_ -split "`t")[0] })
    if (-not $conectados) {
        Write-Host 'La app compiló, pero no veo ningún celular.' -ForegroundColor Yellow
        Write-Host 'Activa la depuración por USB, conéctalo, acepta el aviso y ejecuta otra vez este instalador.'
        return
    }
    foreach ($celular in $conectados) {
        Write-Host 'Mira el celular: si aparece un aviso, pulsa Instalar enseguida.' -ForegroundColor Yellow
        $salida = (& $adb -s $celular install -r $apk 2>&1 | ForEach-Object { "$_" }) -join "`n"
        if ($LASTEXITCODE -ne 0) { throw (Explicar-Fallo $salida $apk) }
    }
    Write-Host "`nLa app ya está en tu celular: Asistente de voz" -ForegroundColor Green
}

function Explicar-Fallo($salida, $apk) {
    $sinCable = "Si no funciona, pasa este archivo al celular y ábrelo allí:`n$apk"
    if ($salida -match 'INSTALL_FAILED_USER_RESTRICTED') {
        return @"
El celular bloqueó la instalación. La app sí compiló.
En Xiaomi, Redmi y POCO:
  1. Ajustes > Ajustes adicionales > Opciones de desarrollador.
  2. Activa "Instalar vía USB". Puede pedir tu cuenta Xiaomi y una SIM.
  3. Deja el celular desbloqueado y ejecuta otra vez este instalador.
  4. Pulsa Instalar enseguida cuando salga el aviso en el celular.
$sinCable
"@
    }
    if ($salida -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
        return 'En el celular hay otra copia de la app, compilada en otro equipo. Desinstala "Asistente de voz" y ejecuta otra vez este instalador.'
    }
    if ($salida -match 'INSTALL_FAILED_INSUFFICIENT_STORAGE') {
        return 'El celular no tiene espacio suficiente. Libera un poco y ejecuta otra vez este instalador.'
    }
    return "La app compiló, pero no se pudo instalar en el celular.`n$salida`n$sinCable"
}

try {
    New-Item -ItemType Directory -Force $temporal | Out-Null
    Paso '1 de 4: JDK 17';                Instalar-Jdk
    Paso '2 de 4: SDK de Android';        Instalar-Sdk
    Paso '3 de 4: Compilar la app';       Compilar-App
    Paso '4 de 4: Instalar en el celular'; Instalar-EnCelular
} catch {
    Write-Host "`nERROR: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
} finally {
    if (Test-Path $temporal) { Remove-Item $temporal -Recurse -Force -ErrorAction SilentlyContinue }
}

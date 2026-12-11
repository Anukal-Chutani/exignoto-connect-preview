param([switch]$PreviewRelease)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$bt = "$env:ANDROID_HOME\build-tools\36.0.0"
$androidJar = "$env:ANDROID_HOME\platforms\android-36\android.jar"
function Run-Tool([string]$Exe, [string[]]$Arguments) {
    & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build command failed: $Exe ($LASTEXITCODE)" }
}
if (!(Test-Path $androidJar)) { throw 'Android API 36 is missing.' }
$build = Join-Path $PSScriptRoot 'build'
# Use a fresh work directory, preserving previous APKs and signing key.
$work = Join-Path $build ([guid]::NewGuid().ToString())
$classes = Join-Path $work 'classes'
$dex = Join-Path $work 'dex'
New-Item -ItemType Directory -Force $classes,$dex | Out-Null
$src = @(Get-ChildItem "$PSScriptRoot\src" -Recurse -Filter '*.java' | ForEach-Object FullName)
$compiled = Join-Path $work 'resources.zip'
$base = Join-Path $work 'base.apk'
$aligned = Join-Path $work 'aligned.apk'
$jar = Join-Path $work 'classes.jar'
Write-Host 'Compiling Android resources...' -ForegroundColor Cyan
Run-Tool "$bt\aapt2.exe" @('compile','--dir',"$PSScriptRoot\res",'-o',$compiled)
Run-Tool "$bt\aapt2.exe" @('link','-I',$androidJar,'--manifest',"$PSScriptRoot\AndroidManifest.xml",'--min-sdk-version','30','--target-sdk-version','36','-o',$base,$compiled)
Write-Host 'Compiling Java and DEX...' -ForegroundColor Cyan
Run-Tool "$env:JAVA_HOME\bin\javac.exe" (@('--release','8','-classpath',$androidJar,'-d',$classes)+$src)
Run-Tool "$env:JAVA_HOME\bin\jar.exe" @('--create','--file',$jar,'-C',$classes,'.')
Run-Tool "$bt\d8.bat" @('--lib',$androidJar,'--min-api','30','--output',$dex,$jar)
Run-Tool "$env:JAVA_HOME\bin\jar.exe" @('uf',$base,'-C',$dex,'classes.dex')
Run-Tool "$bt\zipalign.exe" @('-f','4',$base,$aligned)
if ($PreviewRelease) {
    $keyDir = Join-Path $env:LOCALAPPDATA 'EXIGNOTO-Signing'
    New-Item -ItemType Directory -Force $keyDir | Out-Null
    $key = Join-Path $keyDir 'connect-preview-release.jks'
    if (!(Test-Path $key)) {
        Run-Tool "$env:JAVA_HOME\bin\keytool.exe" @('-genkeypair','-keystore',$key,'-alias','connectpreview','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=EXIGNOTO Preview','-storetype','JKS')
    }
    $apk = Join-Path $build 'EXIGNOTO-Connect-0.3.1-preview.apk'
    Run-Tool "$bt\apksigner.bat" @('sign','--ks',$key,'--ks-key-alias','connectpreview','--out',$apk,$aligned)
    Run-Tool "$bt\apksigner.bat" @('verify','--verbose',$apk)
    Write-Host "Preview APK: $apk" -ForegroundColor Green
    exit 0
}
$key = Join-Path $PSScriptRoot 'connect-debug.jks'
if (!(Test-Path $key)) {
    Run-Tool "$env:JAVA_HOME\bin\keytool.exe" @('-genkeypair','-keystore',$key,'-storepass','android','-keypass','android','-alias','connectdebug','-keyalg','RSA','-keysize','2048','-validity','3650','-dname','CN=EXIGNOTO Local Debug','-storetype','JKS')
}
$apk = Join-Path $build 'EXIGNOTO-Connect-debug.apk'
Run-Tool "$bt\apksigner.bat" @('sign','--ks',$key,'--ks-key-alias','connectdebug','--ks-pass','pass:android','--key-pass','pass:android','--out',$apk,$aligned)
Run-Tool "$bt\apksigner.bat" @('verify','--verbose',$apk)
Write-Host "APK: $apk" -ForegroundColor Green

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
$deps = Join-Path $build 'dependencies'
New-Item -ItemType Directory -Force $deps | Out-Null
$zxing = Join-Path $deps 'core-3.5.3.jar'
$artifact = 'https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar'
if (!(Test-Path $zxing)) {
    $tmp = "$zxing.download"
    Invoke-WebRequest -UseBasicParsing -Uri $artifact -OutFile $tmp
    Move-Item -Force $tmp $zxing
}
# Confirm the downloaded file is a readable JAR; pin the dependency version.
Run-Tool "$env:JAVA_HOME\bin\jar.exe" @('tf',$zxing) | Out-Null
$assets = Join-Path $work 'assets'
New-Item -ItemType Directory -Force $assets | Out-Null
$license = Join-Path $deps 'Apache-2.0.txt'
if (!(Test-Path $license)) {
    Invoke-WebRequest -UseBasicParsing -Uri 'https://www.apache.org/licenses/LICENSE-2.0.txt' -OutFile $license
}
Copy-Item $license (Join-Path $assets 'ZXing-LICENSE.txt')
'ZXing Core 3.5.3, ZXing authors, Apache License 2.0; https://github.com/zxing/zxing' | Set-Content -Encoding UTF8 (Join-Path $assets 'ZXing-attribution.txt')
# Preserve any upstream notices shipped in the dependency.
Push-Location $work
try {
    Run-Tool "$env:JAVA_HOME\bin\jar.exe" @('xf',$zxing,'META-INF')
    Get-ChildItem (Join-Path $work 'META-INF') -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^(NOTICE|LICENSE|COPYING)' } |
        ForEach-Object { Copy-Item $_.FullName (Join-Path $assets ('ZXing-'+$_.Name)) }
} finally { Pop-Location }
$compiled = Join-Path $work 'resources.zip'
$base = Join-Path $work 'base.apk'
$aligned = Join-Path $work 'aligned.apk'
$jar = Join-Path $work 'classes.jar'
Write-Host 'Compiling Android resources...' -ForegroundColor Cyan
Run-Tool "$bt\aapt2.exe" @('compile','--dir',"$PSScriptRoot\res",'-o',$compiled)
Run-Tool "$bt\aapt2.exe" @('link','-I',$androidJar,'--manifest',"$PSScriptRoot\AndroidManifest.xml",'--min-sdk-version','30','--target-sdk-version','36','-A',$assets,'-o',$base,$compiled)
Write-Host 'Compiling Java and DEX...' -ForegroundColor Cyan
Run-Tool "$env:JAVA_HOME\bin\javac.exe" (@('--release','8','-classpath',"$androidJar;$zxing",'-d',$classes)+$src)
$testClasses = Join-Path $work 'test-classes'
New-Item -ItemType Directory -Force $testClasses | Out-Null
Run-Tool "$env:JAVA_HOME\bin\javac.exe" @('--release','8','-classpath',"$classes;$zxing",'-d',$testClasses,"$PSScriptRoot\tests\TagTest.java","$PSScriptRoot\tests\LinkTest.java")
Run-Tool "$env:JAVA_HOME\bin\java.exe" @('-cp',"$testClasses;$classes;$zxing",'io.exignoto.connect.TagTest')
Run-Tool "$env:JAVA_HOME\bin\java.exe" @('-cp',"$testClasses;$classes;$zxing",'io.exignoto.connect.LinkTest')
Run-Tool "$env:JAVA_HOME\bin\jar.exe" @('--create','--file',$jar,'-C',$classes,'.')
Run-Tool "$bt\d8.bat" @('--lib',$androidJar,'--min-api','30','--output',$dex,$jar,$zxing)
Run-Tool "$env:JAVA_HOME\bin\jar.exe" @('uf',$base,'-C',$dex,'classes.dex')
Run-Tool "$bt\zipalign.exe" @('-f','4',$base,$aligned)
if ($PreviewRelease) {
    $keyDir = Join-Path $env:LOCALAPPDATA 'EXIGNOTO-Signing'
    New-Item -ItemType Directory -Force $keyDir | Out-Null
    $key = Join-Path $keyDir 'connect-preview-release.jks'
    if (!(Test-Path $key)) {
        Run-Tool "$env:JAVA_HOME\bin\keytool.exe" @('-genkeypair','-keystore',$key,'-alias','connectpreview','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=EXIGNOTO Preview','-storetype','JKS')
    }
    $apk = Join-Path $build 'EXIGNOTO-Connect-0.4.6-preview2.5.1.apk'
    Run-Tool "$bt\apksigner.bat" @('sign','--ks',$key,'--ks-key-alias','connectpreview','--out',$apk,$aligned)
    Run-Tool "$bt\apksigner.bat" @('verify','--verbose',$apk)
    Write-Host "Preview APK: $apk" -ForegroundColor Green
    exit 0
}
$key = Join-Path $PSScriptRoot 'connect-debug.jks'
if (!(Test-Path $key)) {
    Run-Tool "$env:JAVA_HOME\bin\keytool.exe" @('-genkeypair','-keystore',$key,'-storepass','android','-keypass','android','-alias','connectdebug','-keyalg','RSA','-keysize','2048','-validity','3650','-dname','CN=EXIGNOTO Local Debug','-storetype','JKS')
}
$apk = Join-Path $build 'EXIGNOTO-Connect-preview2.5.1-debug.apk'
Run-Tool "$bt\apksigner.bat" @('sign','--ks',$key,'--ks-key-alias','connectdebug','--ks-pass','pass:android','--key-pass','pass:android','--out',$apk,$aligned)
Run-Tool "$bt\apksigner.bat" @('verify','--verbose',$apk)
Write-Host "APK: $apk" -ForegroundColor Green

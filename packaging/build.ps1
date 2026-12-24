# Builds Voice Modulator with jpackage. The result contains its own Java runtime.
#   packaging\build.ps1                  -> dist\VoiceModulator\VoiceModulator.exe (portable folder)
#   packaging\build.ps1 -Type exe        -> dist\VoiceModulator-1.0.0.exe (installer, needs WiX 3 on PATH)
param([ValidateSet('app-image', 'exe')][string]$Type = 'app-image', [switch]$SkipTests)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)

function Assert-Success($what) { if ($LASTEXITCODE -ne 0) { throw "$what failed with exit code $LASTEXITCODE" } }

# jpackage sits next to the JDK's java.exe but is often not on PATH
$javaHome = $env:JAVA_HOME
if (-not $javaHome) {
    $javaHome = cmd /c "java -XshowSettings:properties -version 2>&1" |
        Where-Object { $_ -match '^\s*java\.home = (.+)$' } | ForEach-Object { $Matches[1].Trim() }
}
$jpackage = Join-Path $javaHome 'bin\jpackage.exe'
[xml]$pom = Get-Content pom.xml
$version = $pom.project.version

$mavenArgs = @('-q', '-B', 'clean', 'package')
if ($SkipTests) { $mavenArgs += '-DskipTests' }
mvn @mavenArgs
Assert-Success 'Maven build'
mvn -q -B dependency:copy-dependencies "-DincludeScope=runtime" "-DoutputDirectory=target/libs"
Assert-Success 'Copying dependencies'

# JavaFX goes on the module path (only the Windows jars), everything else on the class path
New-Item -ItemType Directory target\pkg\input, target\pkg\fx -Force | Out-Null
Copy-Item target\libs\javafx-*-win.jar target\pkg\fx
Copy-Item "target\voice-modulator-$version.jar" target\pkg\input\voice-modulator.jar
Get-ChildItem target\libs\*.jar | Where-Object { $_.Name -notlike 'javafx*' } | Copy-Item -Destination target\pkg\input

if (Test-Path dist) { Remove-Item -Recurse -Force dist }
$options = @(
    '--type', $Type, '--name', 'VoiceModulator', '--app-version', $version, '--vendor', 'Bashmak-Nadejdi',
    '--description', 'Voice Modulator', '--icon', 'packaging\voicemod.ico', '--dest', 'dist',
    '--input', 'target\pkg\input', '--main-jar', 'voice-modulator.jar',
    '--main-class', 'com.voicemodulator.ui.VoiceModulatorApp', '--module-path', 'target\pkg\fx',
    '--add-modules', 'javafx.controls,java.se,jdk.unsupported,jdk.localedata,jdk.crypto.ec,jdk.zipfs',
    '--java-options', '--enable-native-access=javafx.graphics,ALL-UNNAMED', '--java-options', '-Dfile.encoding=UTF-8')
if ($Type -eq 'exe') {
    # per-user install: no administrator rights; a fixed upgrade id lets newer versions replace older ones
    $options += @('--win-per-user-install', '--win-menu', '--win-shortcut', '--win-dir-chooser',
        '--win-upgrade-uuid', '5b0f3c52-8f0e-4c0b-9d63-0c6f2f6e7a41')
}
& $jpackage @options
Assert-Success 'jpackage'
Get-ChildItem dist | ForEach-Object { $_.FullName }
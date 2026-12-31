param([Parameter(Mandatory=$true)][string]$Browser)
$ErrorActionPreference = 'Stop'
$cache = Join-Path $env:USERPROFILE '.gradle/caches/modules-2/files-2.1'
$gson = (Get-ChildItem "$cache/com.google.code.gson/gson/2.13.2" -Recurse -Filter '*.jar' | Select-Object -First 1).FullName
$slf = (Get-ChildItem "$cache/org.slf4j/slf4j-api/2.0.17" -Recurse -Filter '*.jar' | Select-Object -First 1).FullName
$loader = (Get-ChildItem "$cache/net.fabricmc/fabric-loader/0.19.5" -Recurse -Filter '*.jar' | Select-Object -First 1).FullName
$classpath = "fabric-26.2/build/classes/java/main;$gson;$slf;$loader"
New-Item -ItemType Directory -Force build/browser-smoke | Out-Null
javac -cp $classpath -d build/browser-smoke tests/browser/BrowserSmokeTest.java
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
java -cp "build/browser-smoke;$classpath" com.ios27phone.fabric.BrowserSmokeTest $Browser
exit $LASTEXITCODE

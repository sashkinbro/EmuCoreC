# Builds and runs the PC unit tests of the core. Needs Visual Studio Build Tools and CMake.
$ErrorActionPreference = 'Stop'
$root = Resolve-Path "$PSScriptRoot\..\..\..\.."
$build = "$root\app\build\host-tests"

$cmake = (Get-Command cmake -ErrorAction SilentlyContinue).Source
if (-not $cmake) {
    $cmake = Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\cmake\*\bin\cmake.exe" | Sort-Object FullName | Select-Object -Last 1 -ExpandProperty FullName
}

& $cmake -S $PSScriptRoot -B $build -G 'Visual Studio 17 2022' -A x64 | Out-Null
if ($LASTEXITCODE) { exit $LASTEXITCODE }
& $cmake --build $build --config Release -- /v:minimal /nologo
if ($LASTEXITCODE) { exit $LASTEXITCODE }
& "$build\Release\ecc_host_test.exe" --gtest_brief=1
exit $LASTEXITCODE

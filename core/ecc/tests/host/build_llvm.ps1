# Builds LLVM for this PC once, with the AArch64 backend, for the code generation tests of run.ps1.
# Takes about ten minutes. Needs Visual Studio Build Tools and the CMake of the Android SDK.
$ErrorActionPreference = 'Stop'
$root = Resolve-Path "$PSScriptRoot\..\..\..\.."
$build = "$root\app\build\host-llvm"

$bin = Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\cmake\*\bin\ninja.exe" | Sort-Object FullName | Select-Object -Last 1 -ExpandProperty DirectoryName
$vcvars = Get-ChildItem "${env:ProgramFiles(x86)}\Microsoft Visual Studio\2022\*\VC\Auxiliary\Build\vcvars64.bat", "$env:ProgramFiles\Microsoft Visual Studio\2022\*\VC\Auxiliary\Build\vcvars64.bat" -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName

cmd /c "`"$vcvars`" >nul && set" | ForEach-Object {
    if ($_ -match '^([^=]+)=(.*)$') { Set-Item -Path "env:$($Matches[1])" -Value $Matches[2] }
}
$env:PATH = "$bin;$env:PATH"

cmake -S "$root\core\3rdparty\llvm\llvm\llvm" -B $build -G Ninja -DCMAKE_BUILD_TYPE=Release `
    -DLLVM_TARGETS_TO_BUILD=AArch64 -DLLVM_INCLUDE_TESTS=OFF -DLLVM_INCLUDE_BENCHMARKS=OFF -DLLVM_INCLUDE_EXAMPLES=OFF `
    -DLLVM_ENABLE_DIA_SDK=OFF -DLLVM_ENABLE_ZLIB=OFF -DLLVM_ENABLE_ZSTD=OFF -DLLVM_ENABLE_LIBXML2=OFF -DLLVM_ENABLE_ASSERTIONS=ON `
    -DCMAKE_MSVC_RUNTIME_LIBRARY=MultiThreaded
if ($LASTEXITCODE) { exit $LASTEXITCODE }
ninja -C $build llc opt llvm-objdump
exit $LASTEXITCODE

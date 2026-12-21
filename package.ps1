param(
    [Parameter(Mandatory=$true)][string]$JdkHome,
    [Parameter(Mandatory=$true)][string]$JavaFxHome,
    [string]$Version = '1.3.1',
    [string]$Destination = (Join-Path $PSScriptRoot 'dist')
)
$ErrorActionPreference = 'Stop'
$JdkHome = (Resolve-Path -LiteralPath $JdkHome).Path
$JavaFxHome = (Resolve-Path -LiteralPath $JavaFxHome).Path
$Destination = [IO.Path]::GetFullPath($Destination, $PWD.Path)
$image = Join-Path $Destination 'isa Workspace'
if (Test-Path -LiteralPath $image) { throw "Choose a fresh destination: $image" }
$work = Join-Path ([IO.Path]::GetTempPath()) ("isa-build-" + [guid]::NewGuid())
try {
    $null = New-Item -ItemType Directory "$work\lib","$work\input"
    Copy-Item -LiteralPath "$PSScriptRoot\build.ps1" -Destination $work
    Copy-Item -LiteralPath "$PSScriptRoot\src" -Destination $work -Recurse
    $jdbc = 'sqlite-jdbc-3.54.1.0.jar'
    Copy-Item -LiteralPath "$PSScriptRoot\lib\$jdbc" -Destination "$work\lib"
    & "$work\build.ps1" -JdkHome $JdkHome -JavaFxHome $JavaFxHome | Out-Host
    Copy-Item -LiteralPath "$work\build\isa-workspace.jar","$work\lib\$jdbc" -Destination "$work\input"
    $options = @(
        '--type','app-image','--name','isa Workspace','--app-version',$Version,
        '--input',"$work\input",'--dest',"$work\out",
        '--main-jar','isa-workspace.jar','--main-class','app.WorkspaceFx',
        '--module-path',"$JdkHome\jmods;$JavaFxHome\lib",
        '--add-modules','javafx.controls,java.sql,jdk.unsupported,jdk.charsets,jdk.localedata',
        '--java-options','--add-modules=javafx.controls,java.sql,jdk.unsupported'
    )
    & "$JdkHome\bin\jpackage.exe" @options
    if ($LASTEXITCODE) { throw "jpackage failed: $LASTEXITCODE" }
    $built = "$work\out\isa Workspace"
    # JavaFX SDK modular JARs do not contain the Windows native libraries.
    foreach ($dll in 'glass','decora_sse','javafx_font','javafx_iio','prism_common','prism_d3d','prism_sw','msvcp140','msvcp140_1','msvcp140_2','vcruntime140','vcruntime140_1') {
        $target = "$built\runtime\bin\$dll.dll"
        if (!(Test-Path -LiteralPath $target)) {
            Copy-Item -LiteralPath "$JavaFxHome\bin\$dll.dll" -Destination $target
        }
    }
    $null = [IO.Directory]::CreateDirectory($Destination)
    Copy-Item -LiteralPath $built -Destination $image -Recurse
    Write-Output "$image\isa Workspace.exe"
} finally {
    if ((Test-Path -LiteralPath $work) -and (Resolve-Path -LiteralPath $work).Path -eq $work -and
        (Split-Path $work -Parent) -eq [IO.Path]::GetTempPath().TrimEnd('\') -and
        !(Get-Item -LiteralPath $work).LinkType -and
        !(Get-ChildItem -LiteralPath $work -Recurse -Force -Attributes ReparsePoint)) {
        Remove-Item -LiteralPath $work -Recurse -Force
    }
}

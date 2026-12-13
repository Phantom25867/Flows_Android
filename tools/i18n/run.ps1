param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Rest)
$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$java = 'C:\Program Files\Android\Android Studio\jbr\bin\java.exe'
$javac = 'C:\Program Files\Android\Android Studio\jbr\bin\javac.exe'
$srcFile = Join-Path $dir 'I18nTool.java'
$t = [IO.File]::ReadAllText($srcFile)
if ($t.Length -gt 0 -and $t[0] -eq [char]0xFEFF) { [IO.File]::WriteAllText($srcFile, $t.Substring(1), (New-Object Text.UTF8Encoding($false))) }
$classes = Join-Path $dir 'classes'
$stamp = Join-Path $classes 'I18nTool.class'
if (-not (Test-Path $stamp) -or (Get-Item $srcFile).LastWriteTime -gt (Get-Item $stamp).LastWriteTime) {
    New-Item -ItemType Directory -Force $classes | Out-Null
    & $javac -encoding UTF-8 -d $classes $srcFile
    if ($LASTEXITCODE -ne 0) { exit 1 }
}
$env:JAVA_TOOL_OPTIONS = '-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
& $java -cp $classes I18nTool @Rest 2>&1 | Where-Object { $_ -notmatch 'Picked up JAVA_TOOL_OPTIONS' }
exit $LASTEXITCODE

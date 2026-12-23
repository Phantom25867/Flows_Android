# Çeviri kaynaklarından (<dil>.tsv) app/src/main/res/values-*/strings_app.xml dosyalarını üretir.
# tr.tsv anahtar listesinin kaynağıdır; diğer diller ona göre eksik/fazla anahtar ve
# yer tutucu (%1$s) uyumu için denetlenir. Bir sorun bulunursa çıkış kodu 0 olmaz.
#   powershell -File tools\i18n\generate.ps1
$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$res = Join-Path $dir '..\..\app\src\main\res'
$folders = [ordered]@{
    en = 'values'; tr = 'values-tr'; de = 'values-de'; fr = 'values-fr'; es = 'values-es'
    pt = 'values-pt'; it = 'values-it'; pl = 'values-pl'; ja = 'values-ja'; ko = 'values-ko'
    'zh-Hans' = 'values-b+zh+Hans'; 'zh-Hant' = 'values-b+zh+Hant'; nl = 'values-nl'
}
$failed = $false
foreach ($lang in $folders.Keys) {
    $out = Join-Path $res "$($folders[$lang])\strings_app.xml"
    New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
    & (Join-Path $dir 'run.ps1') xml (Join-Path $dir "$lang.tsv") $out (Join-Path $dir 'tr.tsv')
    if ($LASTEXITCODE -ne 0) { Write-Host "HATA: $lang"; $failed = $true }
}
if ($failed) { exit 1 }

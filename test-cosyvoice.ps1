# CosyVoice 云端朗读连通性测试
# 用途：在装 APK 之前，先用真 Key 验证"模型 + 音色"组合到底能不能调通、返回长什么样
# 安全：Key 用安全输入（不回显、不进 transcript、不写文件）；结果文件里只有服务端响应，且 Key 已脱敏
# 运行：双击本文件，或在 PowerShell 里执行 .\test-cosyvoice.ps1

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

# 脚本级兜底：任何未捕获的终止性错误都写进结果文件，避免窗口一闪而过查不到原因
trap {
    try {
        Add-Content -Path (Join-Path $PSScriptRoot 'test-cosyvoice-result.txt') `
            -Value ('脚本异常终止: ' + $_.Exception.Message) -Encoding UTF8 -ErrorAction Stop
    } catch { }
    break
}

# 结果落盘：供助手读取分析；只写服务端响应与状态，不写 Key
$logFile = Join-Path $PSScriptRoot 'test-cosyvoice-result.txt'
if (Test-Path $logFile) { Remove-Item $logFile -Force }

function Say([string]$msg, [string]$color = 'Gray') {
    Write-Host $msg -ForegroundColor $color
    # 结果文件可能被杀毒/索引等瞬时占用，重试几次，不让一次 IO 失败弄死整个测试
    for ($i = 0; $i -lt 5; $i++) {
        try {
            Add-Content -Path $logFile -Value $msg -Encoding UTF8 -ErrorAction Stop
            break
        } catch {
            Start-Sleep -Milliseconds 400
        }
    }
}

# 业务空间专属域名（官方公告：dashscope.aliyuncs.com 自 2026-09-30 起进入维护状态）
$endpoint = 'https://ws-pfncsi2htn78tyui.cn-beijing.maas.aliyuncs.com/api/v1/services/audio/tts/SpeechSynthesizer'

Say '粘贴你的百炼 API Key（sk-ws- 开头）。输入不会显示，粘完直接回车。' 'Cyan'
$secure = Read-Host -Prompt 'API Key' -AsSecureString
$bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
$key = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
[System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
if ([string]::IsNullOrWhiteSpace($key)) { Say '没有输入 Key，退出' 'Yellow'; exit 1 }

# 三组测试：前两组预期成功，第三组预期失败（用来验证"v3.5 没有系统音色"这个判断）
$cases = @(
    @{ model = 'cosyvoice-v3-flash';   voice = 'loongabby_v3'; expect = '成功'; note = 'App 默认组合：美式女声，不支持情感指令' },
    @{ model = 'cosyvoice-v3-flash';   voice = 'longanyang';   expect = '成功'; note = '对照：支持中文情感指令的系统音色' },
    @{ model = 'cosyvoice-v3.5-flash'; voice = 'loongabby_v3'; expect = '失败'; note = 'v3.5 官方标注无系统音色，应当报错' }
)

foreach ($c in $cases) {
    Say ''
    Say ('==== {0} + {1} （预期{2}）====' -f $c.model, $c.voice, $c.expect) 'Cyan'
    Say $c.note 'DarkGray'

    $body = @{
        model = $c.model
        input = @{
            text           = "Hello! Let's practice English together. What did you do today?"
            voice          = $c.voice
            format         = 'mp3'
            sample_rate    = 24000
            volume         = 50
            rate           = 1.0
            language_hints = @('en')
        }
    } | ConvertTo-Json -Depth 5

    try {
        Say '正在请求服务端（最长等 30 秒）…' 'DarkGray'
        $resp = Invoke-RestMethod -Uri $endpoint -Method Post -TimeoutSec 30 `
            -Headers @{ Authorization = "Bearer $key" } `
            -ContentType 'application/json; charset=utf-8' `
            -Body ([Text.Encoding]::UTF8.GetBytes($body))

        # 音频 URL 带签名，属于临时凭据，只打印前 80 字符
        $url = $resp.output.audio.url
        $preview = if ($url) { $url.Substring(0, [Math]::Min(80, $url.Length)) + '...' } else { '(无)' }
        Say ('request_id = {0}' -f $resp.request_id)
        Say ('计费字符数  = {0}' -f $resp.usage.characters)
        Say ('finish      = {0}' -f $resp.output.finish_reason)
        Say ('audio.url   = {0}' -f $preview)

        if ($c.expect -eq '成功' -and $url) {
            $safeName = (($c.model + '_' + $c.voice) -replace '[.\-]', '_') + '.mp3'
            $out = Join-Path ([Environment]::GetFolderPath('Desktop')) $safeName
            Say '正在下载音频到桌面…' 'DarkGray'
            Invoke-WebRequest -Uri $url -OutFile $out -TimeoutSec 60
            Say ('已下载并准备播放: {0}' -f $out) 'Green'
            Start-Process $out
        } elseif ($c.expect -eq '成功') {
            Say 'HTTP 200 但没有 audio.url —— 响应结构和文档不一致，把上面的原文发我' 'Yellow'
        } else {
            Say '意外成功：v3.5 竟然能用系统音色，把响应发我，我改默认模型' 'Yellow'
        }
    }
    catch {
        # PS 5.1 的 ErrorDetails 经常是空的，直接读响应流才能拿到服务端的 code/message
        $detail = $null
        if ($_.Exception.Response) {
            try {
                $reader = New-Object System.IO.StreamReader(
                    $_.Exception.Response.GetResponseStream(), [System.Text.Encoding]::UTF8)
                $detail = $reader.ReadToEnd()
                $reader.Close()
            } catch { }
        }
        if (-not $detail) { $detail = $_.ErrorDetails.Message }
        if (-not $detail) { $detail = $_.Exception.Message }
        if ($c.expect -eq '失败') {
            Say '符合预期（该组合确实不可用）:' 'Green'
        } else {
            Say '调用失败:' 'Red'
        }
        Say ($detail -replace [regex]::Escape($key), 'sk-ws-****（已脱敏）')
    }
}

Say ''
Say '测试结束。结果已写入 test-cosyvoice-result.txt，助手会自动读取。' 'Cyan'
Say '按回车关闭本窗口。' 'Cyan'
Read-Host | Out-Null

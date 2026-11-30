# MiniMax 情感朗读连通性测试（走阿里云百炼）
# 用途：验证你的百炼 Key 能否调 MiniMax，并试听 6 个官方英文音色 + 情感效果
# 安全：Key 用安全输入（不回显、不进 transcript、不写文件）；结果文件只有服务端响应，Key 已脱敏
# 运行：双击本文件，或在 PowerShell 里执行 .\test-minimax.ps1

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

trap {
    try {
        Add-Content -Path (Join-Path $PSScriptRoot 'test-minimax-result.txt') `
            -Value ('脚本异常终止: ' + $_.Exception.Message) -Encoding UTF8 -ErrorAction Stop
    } catch { }
    break
}

$logFile = Join-Path $PSScriptRoot 'test-minimax-result.txt'
if (Test-Path $logFile) { Remove-Item $logFile -Force }

function Say([string]$msg, [string]$color = 'Gray') {
    Write-Host $msg -ForegroundColor $color
    for ($i = 0; $i -lt 5; $i++) {
        try {
            Add-Content -Path $logFile -Value $msg -Encoding UTF8 -ErrorAction Stop
            break
        } catch {
            Start-Sleep -Milliseconds 400
        }
    }
}

# 百炼标准接口（官方文档核实；注意：和 CosyVoice 的业务空间专属域名不同）
$endpoint = 'https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation'
$model = 'MiniMax/speech-2.8-turbo'

Say '粘贴你的百炼 API Key。输入不会显示，粘完直接回车。' 'Cyan'
Say '提示：如果之前 CosyVoice 用的是 sk-ws- 开头的专属 Key，这里也可以先试它；' 'DarkGray'
Say '若报鉴权错误，请改用百炼控制台首页的标准 API Key（sk- 开头）。' 'DarkGray'
$secure = Read-Host -Prompt 'API Key' -AsSecureString
$bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
$key = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
[System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
if ([string]::IsNullOrWhiteSpace($key)) { Say '没有输入 Key，退出' 'Yellow'; exit 1 }

# 6 个官方英文音色全部试听（同一句话），最后加一组"同一音色 平静 vs 高兴"情感对比
$sentence = "You did a really great job today! I'm so proud of you. Let's keep going, okay?"
$voices = @(
    @{ id = 'English_Graceful_Lady';     name = '优雅女声' },
    @{ id = 'English_Whispering_girl';   name = '轻柔女声' },
    @{ id = 'English_Trustworthy_Man';   name = '可信男声' },
    @{ id = 'English_Gentle-voiced_man'; name = '温柔男声' },
    @{ id = 'English_Diligent_Man';      name = '勤奋男声' },
    @{ id = 'English_Aussie_Bloke';      name = '澳洲男声' }
)

$desktop = [Environment]::GetFolderPath('Desktop')
$player = New-Object -ComObject WMPlayer.OCX

function Play-Mp3([string]$path, [int]$seconds) {
    try {
        $player.URL = $path
        $player.controls.play()
        Start-Sleep -Seconds $seconds
        $player.controls.stop()
    } catch {
        Say ('自动播放失败，请手动双击桌面文件试听: ' + $path) 'Yellow'
    }
}

function Invoke-Case([string]$voiceId, [string]$emotion, [string]$tag) {
    Say ''
    Say ('==== {0}（情感: {1}）====' -f $voiceId, $(if ($emotion) { $emotion } else { '自动' })) 'Cyan'

    $voiceSetting = @{
        voice_id = $voiceId
        speed    = 1.0
        vol      = 1.0
        pitch    = 0
        language_boost = 'English'
    }
    if ($emotion) { $voiceSetting.emotion = $emotion }

    $body = @{
        model = $model
        input = @{
            text          = $sentence
            voice_setting = $voiceSetting
            audio_setting = @{ sample_rate = 24000; bitrate = 128000; format = 'mp3'; channel = 1 }
        }
    } | ConvertTo-Json -Depth 6

    try {
        Say '正在请求服务端（最长等 40 秒）…' 'DarkGray'
        $resp = Invoke-RestMethod -Uri $endpoint -Method Post -TimeoutSec 40 `
            -Headers @{ Authorization = "Bearer $key" } `
            -ContentType 'application/json; charset=utf-8' `
            -Body ([Text.Encoding]::UTF8.GetBytes($body))

        $code = $resp.output.base_resp.status_code
        Say ('request_id  = {0}' -f $resp.request_id)
        Say ('状态码      = {0}（0 为成功）' -f $code)
        Say ('计费字符数  = {0}' -f $resp.usage.characters)

        if ($code -ne 0) {
            Say ('服务端报错: {0}' -f $resp.output.base_resp.status_msg) 'Red'
            return
        }
        $hex = $resp.output.data.audio
        if (-not $hex) { Say '状态 0 但没有音频数据，把结果文件发我' 'Yellow'; return }

        $bytes = [byte[]]::new($hex.Length / 2)
        for ($i = 0; $i -lt $bytes.Length; $i++) {
            $bytes[$i] = [Convert]::ToByte($hex.Substring($i * 2, 2), 16)
        }
        $safeName = ('minimax_' + ($voiceId -replace '[^A-Za-z0-9]', '_') + '_' + $tag + '.mp3')
        $out = Join-Path $desktop $safeName
        [IO.File]::WriteAllBytes($out, $bytes)
        Say ('已保存到桌面并播放: {0}（{1} 字节）' -f $safeName, $bytes.Length) 'Green'
        Play-Mp3 $out 10
    }
    catch {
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
        Say '调用失败:' 'Red'
        Say ($detail -replace [regex]::Escape($key), '****（已脱敏）')
    }
}

foreach ($v in $voices) {
    Say ('音色说明: {0} = {1}' -f $v.id, $v.name) 'DarkGray'
    Invoke-Case $v.id $null 'auto'
}

# 情感对比：同一音色，平静 vs 高兴（文本本身偏鼓励，听自动情感与指定情感的差别）
Invoke-Case 'English_Graceful_Lady' 'calm'  'calm'
Invoke-Case 'English_Graceful_Lady' 'happy' 'happy'

Say ''
Say '测试结束。结果已写入 test-minimax-result.txt。' 'Cyan'
Say '请告诉我：1) 老师/妈妈/朋友 各想用哪个音色；2) 情感对比有没有明显差别。' 'Cyan'
Say '按回车关闭本窗口。' 'Cyan'
Read-Host | Out-Null
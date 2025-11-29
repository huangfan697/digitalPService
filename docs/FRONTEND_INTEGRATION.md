# Frontend Integration (Web)

面向 Web 端对接 Three.js/VRM 3D 角色和实时语音通道的说明。

## WebSocket 语音通道
- URL: `ws://<host>:8899/ws/voice`
- 上行：
  - 推荐：16k Hz, mono, PCM (little-endian 16-bit) 分片，20–40ms 发送二进制帧。
  - 调试：可发送文本帧，后端会走文本链路。
- 下行（文本帧 JSON，字段见 `model/DownstreamMessage`）：
  - `type:"TEXT"`：`{type:"TEXT", role:"asr|llm|system", text:"...", emotion:"optional"}` —— 文本中间态/回复，可携带情绪标签驱动表情
  - `type:"VISEME"`：`{type:"VISEME", viseme:{phoneme:"AA", start:0.00, end:0.20}}` —— 口型时间轴
  - `type:"AUDIO"`：`{type:"AUDIO", audio:"<base64 pcm16k>"}` —— PCM 音频 chunk
  - `type:"EVENT"`：`{type:"EVENT", event:"tts_complete"}` —— 事件通知

## 前端采集与发送示例（伪代码）
```js
const ws = new WebSocket("ws://localhost:8899/ws/voice");
ws.binaryType = "arraybuffer";

ws.onmessage = (evt) => {
  const msg = JSON.parse(evt.data);
  switch (msg.type) {
    case "TEXT":   handleText(msg); break;
    case "AUDIO":  handlePcm(base64ToArrayBuffer(msg.audio)); break;
    case "VISEME": handleViseme(msg.viseme); break;
    case "EVENT":  handleEvent(msg.event); break;
  }
};

// 采集麦克风，重采样 16k mono，可用 AudioWorklet；每 20–40ms 发送
function sendPcmChunk(pcmInt16Array) {
  ws.send(pcmInt16Array.buffer);
}
```

## 音频播放
- 解码：`Uint8Array` ← base64 解码 `audio`，视为 16-bit PCM。
- 播放：用 `AudioWorklet`/`ScriptProcessorNode` 写入 `AudioBuffer` 或自定义 PCM 队列，避免延迟抖动。

## 3D 口型/表情驱动（重点）
- 口型：监听 `VISEME`，按 `start/end` 驱动 blendshape/骨骼嘴型；当前阿里云 REST TTS 无 viseme，可用能量驱动兜底（音频能量→嘴巴开合）。
- 表情：`TEXT` 消息的 `emotion`（可选）用于驱动表情/动作；无标签时保持中性或沿用上一条。

### 口型对接步骤（含兜底方案）
1) 订阅 `AUDIO` 与 `VISEME`：若有 `VISEME`，优先使用；否则用 `AUDIO` 的实时能量驱动嘴型开合。
2) 建立时间线：对每个 viseme `{phoneme,start,end}`，在渲染循环中根据当前播放时间插值嘴型权重（ease in/out 避免跳变）。
3) Blendshape 映射示例（按需调整）：`AA/AH -> A 形`, `EH/AE -> E 形`, `IY/IH -> I 形`, `OW/AO/UH -> O 形`, `UW -> U 形`, `M/B/P -> closed`。
4) 能量兜底：从播放的 PCM 建立 `AudioContext`/`AnalyserNode`，取瞬时能量，映射到嘴巴开合（设置上下限，平滑滤波）。

### 表情/情绪标签对接
- 消息来源：`TEXT` 下行可能包含 `emotion`（如 `neutral`, `happy`, `sad`, `surprised`, `angry`），可扩展更细颗粒度。
- 映射建议：将 emotion 转换为表情 blendshape/动作权重，并设置衰减时间（例如 1–2 秒后回到中性）。
- 强度调节：可从回复文本中再解析语气（如感叹号、音量）叠加到表情力度，避免表情突然切换。

## 文本模式（调试/非语音）
- HTTP：
  - `/api/chat`：body `{"text":"你好","sessionId":"可选"}` → `{"reply":"..."}`（仅文本）。
  - `/api/chat-tts`：body `{"text":"你好"}` → `{"reply":"...","audio":"<base64 pcm16k>","emotion":null}`（文本+音频，适合“文字输入、语音输出”）。
- WS：直接 `ws.send("你好")`，后端会返回 TEXT/VISEME/AUDIO。

## 对接注意
- 跨域：`WebSocketConfig` 目前允许 `*`，生产需收紧。
- 编码：后端期望 16k PCM。若浏览器采样率 44.1k/48k，请重采样。
- 流控：前端可在发送端添加队列和丢弃策略，避免网络抖动导致堆积。
- 安全：生产环境添加鉴权（如签名参数、Cookie/JWT、Origin 校验）。

# 口型驱动（无 viseme，能量兜底方案）

当前使用阿里云 REST TTS，不提供 viseme 时间轴。可在前端通过音频能量驱动嘴型开合，达到“数字人说话不木”的效果，待接入支持 viseme 的 TTS 后可平滑切换。

## 端到端流程
1) 前端文本 → WebSocket 文本帧（或 `/api/chat-tts`）发送到后端。
2) 后端 LLM 生成回复 → TTS 合成 → 下发：
   - `TEXT(role=llm, emotion=可选)`：用于字幕/表情
   - `AUDIO`：base64 PCM16k，连续多个 chunk 或一次性整段
   - `EVENT tts_complete`：本轮语音结束
3) 前端播放 `AUDIO`，同时用音频能量驱动嘴型。

## 前端口型驱动步骤（能量兜底）
1) WebSocket 收到 `AUDIO`：base64 → `ArrayBuffer` → `AudioContext` 解码/播放。
2) 在播放链路添加 `AnalyserNode`（或自定义 Worklet）获取实时音频能量：
   - 取时域数据 `getByteTimeDomainData`，计算 RMS/峰值，得到 `energy`。
3) 将能量映射到嘴巴开合：
   - `open = clamp((energy - noiseFloor) * gain, minOpen, maxOpen)`
   - 对 `open` 做平滑滤波（如 `open = openPrev * 0.7 + open * 0.3`），避免抖动。
4) 在渲染循环中将 `open` 写入模型的嘴型 blendshape/骨骼（例如 VRM 的 `mouthOpen` 或自定义权重）。

### 伪代码示例（口型能量驱动）
```js
// 解码并播放，同时驱动嘴型
async function playPcmAndDriveMouth(base64) {
  const pcm = base64ToArrayBuffer(base64);
  const audioBuffer = await audioCtx.decodeAudioData(pcm);
  const src = audioCtx.createBufferSource();
  src.buffer = audioBuffer;

  const analyser = audioCtx.createAnalyser();
  analyser.fftSize = 2048;

  src.connect(analyser).connect(audioCtx.destination);
  src.start();

  const data = new Uint8Array(analyser.fftSize);
  function tick() {
    analyser.getByteTimeDomainData(data);
    // 归一化到 [-1,1]，计算 RMS
    let sum = 0;
    for (let i = 0; i < data.length; i++) {
      const v = (data[i] - 128) / 128;
      sum += v * v;
    }
    const rms = Math.sqrt(sum / data.length);
    // 映射到嘴型
    const noiseFloor = 0.02;
    const gain = 12; // 放大倍数
    let open = Math.max(0, (rms - noiseFloor) * gain);
    open = Math.min(open, 1);
    // 平滑
    mouthOpen = mouthOpen * 0.7 + open * 0.3;
    setMouthBlendshape(mouthOpen);
    requestAnimationFrame(tick);
  }
  requestAnimationFrame(tick);
}
```

## 表情与真实感增强
- 利用 `TEXT` 的 `emotion` 字段映射表情权重，并设衰减回中性（1–2s）。
- 加入眨眼/呼吸等低频动画，与嘴型独立运行。
- 语音结束 (`EVENT tts_complete`) 时平滑收口，避免突然闭嘴。
- 如使用字幕，确保字幕与嘴型/音频时间一致，可在播放开始时同步计时。

## 升级为 viseme 时的改动
- 后端：在 `TtsService.stream` 推送 `VISEME` 事件 `{phoneme,start,end}`。
- 前端：优先使用 viseme 时间轴驱动嘴型；没有 viseme 时回退到能量驱动（保持兜底逻辑）。***

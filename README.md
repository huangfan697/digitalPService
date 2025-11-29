# Avatar Agent Backend (Maven, WebFlux + Reactor Netty)

Spring Boot WebFlux 后端骨架（基于 Reactor Netty），提供 WebSocket 语音通道和 HTTP 文本聊天接口，便于对接 Web 端 3D 数字人教学场景。默认集成阿里云流式 TTS（NLS SDK）。

## 快速开始
- 运行：`mvn spring-boot:run`
- 健康检查：`curl http://localhost:8899/actuator/health`
- 配置阿里云 TTS（必填）：在环境变量或 `application.yml` 设置
  - `aliyun.tts.app-key`
  - `aliyun.tts.token`（需定期刷新）
  - 可选：`aliyun.tts.voice`（默认 xiaoyun）、`aliyun.tts.format`（默认 pcm）、`aliyun.tts.sample-rate`（默认 16000）、`aliyun.tts.url`（默认官方网关）
- 配置通义千问（DashScope 兼容模式）：
  - `llm.api.base-url`（默认 `https://dashscope.aliyuncs.com/compatible-mode`）
  - `llm.api.key`（必填）
  - `llm.model`（默认 `qwen-turbo`）
- 配置阿里云 ASR（实时语音）：
  - 复用 `aliyun.tts.app-key`、`aliyun.tts.token`、`aliyun.tts.url`，用于 ASR 识别

## 接口
- WebSocket：`ws://localhost:8899/ws/voice`
  - 上行：16k mono PCM 分片（二进制）。调试可直接发文本帧，服务端也会处理。
  - 下行（文本帧 JSON）：
    - `{"type":"TEXT","role":"asr|llm|system","text":"...","emotion":"optional"}`
    - `{"type":"VISEME","viseme":{"phoneme":"AA","start":0.0,"end":0.2}}`
    - `{"type":"AUDIO","audio":"<base64 pcm16k>"}`
    - `{"type":"EVENT","event":"tts_complete"}`
- 文本聊天：`POST /api/chat`，body `{"text":"你好","sessionId":"可选"}` → `{"reply":"..."}`。
- 文本→语音：`POST /api/chat-tts`，body `{"text":"你好"}` → `{"reply":"...", "audio":"<base64 pcm16k>", "emotion":null}`。

## 前端对接要点（Web）
- 连接：`const ws = new WebSocket("ws://localhost:8899/ws/voice");`
- 采集：`MediaRecorder/AudioWorklet` 获取麦克风，重采样 16k，20–40ms 分片 `ws.send(blobOrArrayBuffer)`.
- 播放：收到 `type:"AUDIO"` 后 base64 解码为 PCM，写入 `AudioWorklet`/`ScriptProcessorNode` 播放。
- 口型：监听 `type:"VISEME"`，按 `start/end` 驱动 blendshape/骨骼嘴型；若没有 viseme，可用能量开合。
- 文本调试：`ws.send("你好")` 可走文本链路；或用 `POST /api/chat`。

## 服务端实现提示
- 替换 `AsrService` 调用云/本地 ASR（腾讯云/讯飞/火山/Whisper.cpp）。
- 默认 `TtsService` 接阿里云 REST TTS（单次返回 PCM，无 viseme）。若要口型精准，建议接入支持 phoneme/viseme 时间轴的 TTS。
- 替换 `TtsService` 为流式 TTS，回调中按 chunk 调用 `onAudio`，有音素时间轴则映射为 `VisemeEvent` 调用 `onViseme`。
- 替换 `LlmService` 调用大模型，可携带 `ConversationState` 里的历史；接入 RAG 时在此处拼接检索结果。
- 可在 `PipelineService` 中改为更精细的流水线（VAD、分片合并、并行 ASR+LLM+TTS）。

## 目录
- `src/main/java/com/example/avatar/AvatarApplication.java`：入口
- `config/WebSocketConfig.java`：WS 路由
- `controller/VoiceWebSocketHandler.java`：语音 WS 处理
- `controller/ChatController.java`：文本 API
- `service/*`：ASR/TTS/LLM/Pipeline 逻辑（内含 TODO stub）
- `model/*, dto/*`：消息模型、会话态

# Project Structure

面向教学场景的数字人后端骨架（Spring Boot + WebSocket）。目录与职责如下：

```
avatar-agent/                # Maven 项目根（Spring WebFlux + Reactor Netty, port 8899）
├── pom.xml                  # 构建与依赖
├── README.md                # 总览与快速开始
├── docs/
│   ├── PROJECT_STRUCTURE.md # 本文件，目录说明
│   ├── FRONTEND_INTEGRATION.md # 前端对接说明
│   └── MOUTH_DRIVE.md         # 口型驱动（无 viseme 能量兜底）
└── src/main/java/com/example/avatar
    ├── AvatarApplication.java        # Spring Boot 入口
    ├── config/
    │   ├── AliyunTtsProperties.java  # 阿里云 TTS 配置
    │   ├── WebSocketConfig.java      # 注册 /ws/voice 路由
    │   └── WebClientConfig.java      # WebClient Bean 配置
    ├── controller/
    │   ├── VoiceWebSocketHandler.java# 语音 WS 处理（二进制音频、文本调试）
    │   ├── ChatController.java       # POST /api/chat 文本接口
    │   └── ChatTtsController.java    # POST /api/chat-tts 文本+音频
    ├── dto/
    │   ├── ChatRequest.java          # 文本请求
    │   ├── ChatResponse.java         # 文本响应
    │   ├── ChatTtsResponse.java      # 文本+音频响应
    │   └── VisemeEvent.java          # 口型事件
    ├── model/
    │   ├── ConversationState.java    # 会话上下文
    │   ├── DownstreamMessage.java    # WS 下行统一封装
    │   └── MessageType.java          # 下行类型枚举
    └── service/
        ├── PipelineService.java      # 串联 ASR→LLM→TTS→WS 下发
        ├── AsrService.java           # TODO: 接入云/本地 ASR
        ├── LlmService.java           # 通义千问（DashScope兼容）示例
        └── TtsService.java           # 阿里云 TTS（REST），可扩展流式/viseme
```

实现提示：
- 在 `service` 层替换各 SDK：ASR（腾讯云/讯飞/火山/Whisper.cpp），TTS（需流式+phoneme/viseme），LLM（云或本地，结合 `ConversationState`）。
- `PipelineService` 现在用线程池异步处理，方便后续加入 VAD、分片合并、并行流水线。
- 如需配置、密钥，建议新增 `application.yml`，用 Spring 配置属性绑定。

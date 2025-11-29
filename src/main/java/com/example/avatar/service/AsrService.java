package com.example.avatar.service;

import com.alibaba.nls.client.protocol.InputFormatEnum;
import com.alibaba.nls.client.protocol.NlsClient;
import com.alibaba.nls.client.protocol.SampleRateEnum;
import com.alibaba.nls.client.protocol.asr.SpeechRecognizer;
import com.alibaba.nls.client.protocol.asr.SpeechRecognizerListener;
import com.alibaba.nls.client.protocol.asr.SpeechRecognizerResponse;
import com.example.avatar.config.AliyunTtsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

@Service
public class AsrService {
    private static final Logger log = LoggerFactory.getLogger(AsrService.class);

    private final AliyunTtsProperties props;

    private static class RecognizerSession {
        NlsClient client;
        SpeechRecognizer recognizer;
        Consumer<String> onText;
    }

    private final Map<String, RecognizerSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, Long> lastSendTs = new ConcurrentHashMap<>();
    private final Map<String, Consumer<String>> consumers = new ConcurrentHashMap<>();
    private final Map<String, String> lastResult = new ConcurrentHashMap<>();
    // 控制是否转发中间结果，避免一句话多次触发
    private final boolean forwardPartial = false;

    public AsrService(AliyunTtsProperties props) {
        this.props = props;
    }

    public void startSession(String sessionId, Consumer<String> onText) {
        if (sessions.containsKey(sessionId)) {
            return;
        }
        if (props.getAppKey() == null || props.getToken() == null) {
            log.warn("Aliyun ASR appKey/token not configured, ASR disabled");
            return;
        }
        consumers.put(sessionId, onText);
        try {
            NlsClient client = props.getUrl() == null || props.getUrl().isBlank()
                    ? new NlsClient(props.getToken())
                    : new NlsClient(props.getUrl(), props.getToken());

            SpeechRecognizerListener listener = new SpeechRecognizerListener() {
                @Override
                public void onRecognitionResultChanged(SpeechRecognizerResponse response) {
                    if (!forwardPartial) {
                        return;
                    }
                    String text = response.getRecognizedText();
                    if (text != null && !text.isBlank()) {
                        if (!text.equals(lastResult.get(sessionId))) {
                            lastResult.put(sessionId, text);
                            onText.accept(text);
                        }
                    }
                }

                @Override
                public void onRecognitionCompleted(SpeechRecognizerResponse response) {
                    String text = response.getRecognizedText();
                    if (text != null && !text.isBlank()) {
                        lastResult.put(sessionId, text);
                        onText.accept(text);
                    }
                }

                @Override
                public void onStarted(SpeechRecognizerResponse response) {
                    log.info("ASR started taskId={} session={}", response.getTaskId(), sessionId);
                }

                @Override
                public void onFail(SpeechRecognizerResponse response) {
                    log.warn("ASR fail taskId={}, status={}, text={}",
                            response.getTaskId(), response.getStatus(), response.getStatusText());
                    restartSession(sessionId);
                }
            };

            SpeechRecognizer recognizer = new SpeechRecognizer(client, listener);
            recognizer.setAppKey(props.getAppKey());
            recognizer.setFormat(InputFormatEnum.PCM);
            recognizer.setSampleRate(SampleRateEnum.SAMPLE_RATE_16K);
            recognizer.setEnableIntermediateResult(true);
            recognizer.start();

            RecognizerSession rs = new RecognizerSession();
            rs.client = client;
            rs.recognizer = recognizer;
            rs.onText = onText;
            sessions.put(sessionId, rs);
            lastSendTs.put(sessionId, System.currentTimeMillis());
        } catch (Exception e) {
            log.warn("ASR start session error: {}", e.getMessage());
        }
    }

    public void sendAudio(String sessionId, ByteBuffer audio) {
        RecognizerSession rs = sessions.get(sessionId);
        Consumer<String> consumer = consumers.get(sessionId);
        if (consumer == null) {
            consumer = text -> processRecognized(sessionId, text);
            consumers.put(sessionId, consumer);
        }
        long now = System.currentTimeMillis();
        Long last = lastSendTs.get(sessionId);
        // If idle for too long, reset session
        if (last != null && now - last > 3000) {
            restartSession(sessionId);
            rs = null;
        }
        if (rs == null) {
            startSession(sessionId, consumer);
            rs = sessions.get(sessionId);
            if (rs == null) return;
        }
        byte[] bytes = new byte[audio.remaining()];
        audio.get(bytes);
        try {
            rs.recognizer.send(bytes, bytes.length);
            lastSendTs.put(sessionId, now);
        } catch (Exception e) {
            log.warn("ASR send audio error: {}", e.getMessage());
            // try restart once if recognizer was closed
            restartSession(sessionId);
        }
    }

    public void stopSession(String sessionId) {
        RecognizerSession rs = sessions.remove(sessionId);
        if (rs == null) {
            return;
        }
        lastSendTs.remove(sessionId);
        try {
            rs.recognizer.stop();
        } catch (Exception e) {
            log.warn("ASR stop error: {}", e.getMessage());
        } finally {
            rs.recognizer.close();
            rs.client.shutdown();
        }
    }

    private void restartSession(String sessionId) {
        stopSession(sessionId);
        Consumer<String> consumer = consumers.get(sessionId);
        if (consumer != null) {
            startSession(sessionId, consumer);
        }
    }

    private void processRecognized(String sessionId, String text) {
        // Placeholder for any per-session handling if needed
    }
}

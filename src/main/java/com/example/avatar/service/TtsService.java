package com.example.avatar.service;

import com.alibaba.nls.client.protocol.NlsClient;
import com.alibaba.nls.client.protocol.OutputFormatEnum;
import com.alibaba.nls.client.protocol.SampleRateEnum;
import com.alibaba.nls.client.protocol.tts.SpeechSynthesizer;
import com.alibaba.nls.client.protocol.tts.SpeechSynthesizerListener;
import com.alibaba.nls.client.protocol.tts.SpeechSynthesizerResponse;
import com.example.avatar.config.AliyunTtsProperties;
import com.example.avatar.dto.VisemeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;

@Service
public class TtsService {
    private static final Logger log = LoggerFactory.getLogger(TtsService.class);
    private final AliyunTtsProperties props;

    public TtsService(AliyunTtsProperties props) {
        this.props = props;
    }

    public interface TtsListener {
        void onViseme(VisemeEvent viseme);
        void onAudio(byte[] pcm);
        void onComplete();
    }

    /**
     * 使用阿里云 NLS WebSocket 流式 TTS。
     * 注意：token 需定期刷新；暂不输出 viseme（官方未提供）。
     */
    public void stream(String text, TtsListener listener) {
        if (props.getAppKey() == null || props.getToken() == null) {
            log.warn("Aliyun TTS appKey/token not configured, skip TTS");
            listener.onComplete();
            return;
        }
        long start = System.currentTimeMillis();
        final long[] firstChunkTime = {0L};

        NlsClient client = null;
        SpeechSynthesizer synthesizer = null;
        try {
            client = props.getUrl() == null || props.getUrl().isBlank()
                    ? new NlsClient(props.getToken())
                    : new NlsClient(props.getUrl(), props.getToken());

            SpeechSynthesizerListener sdkListener = new SpeechSynthesizerListener() {
                private boolean firstBinary = true;

                @Override
                public void onMessage(ByteBuffer message) {
                    byte[] bytes = new byte[message.remaining()];
                    message.get(bytes);
                    if (firstBinary) {
                        firstBinary = false;
                        firstChunkTime[0] = System.currentTimeMillis();
                        log.info("Aliyun TTS first chunk {} bytes, latency={}ms", bytes.length, (firstChunkTime[0] - start));
                    }
                    listener.onAudio(bytes);
                }

                @Override
                public void onComplete(SpeechSynthesizerResponse response) {
                    listener.onComplete();
                }

                @Override
                public void onFail(SpeechSynthesizerResponse response) {
                    log.warn("Aliyun TTS fail taskId={}, status={}, text={}",
                            response.getTaskId(), response.getStatus(), response.getStatusText());
                    listener.onComplete();
                }
            };

            synthesizer = new SpeechSynthesizer(client, sdkListener);
            synthesizer.setAppKey(props.getAppKey());
            synthesizer.setFormat(OutputFormatEnum.PCM);
            synthesizer.setSampleRate(SampleRateEnum.SAMPLE_RATE_16K);
            synthesizer.setVoice(props.getVoice());
            synthesizer.setText(text);

            synthesizer.start();
            synthesizer.waitForComplete();
            long cost = System.currentTimeMillis() - start;
            log.info("TTS stream complete cost={}ms textLen={}", cost, text == null ? 0 : text.length());
        } catch (Exception e) {
            log.warn("Aliyun TTS stream error: {}", e.getMessage());
            listener.onComplete();
        } finally {
            if (synthesizer != null) {
                synthesizer.close();
            }
            if (client != null) {
                client.shutdown();
            }
        }
    }

    /**
     * 提供非流式（聚合）调用，方便 HTTP `/api/chat-tts`。
     */
    public byte[] synthesize(String text) {
        final ByteArrayOutputCollector collector = new ByteArrayOutputCollector();
        stream(text, new TtsListener() {
            @Override
            public void onViseme(VisemeEvent viseme) {
                // no-op
            }

            @Override
            public void onAudio(byte[] pcm) {
                collector.append(pcm);
            }

            @Override
            public void onComplete() {
                collector.markComplete();
            }
        });
        return collector.toByteArray();
    }

    private static class ByteArrayOutputCollector {
        private byte[] data = new byte[0];
        private boolean complete;

        synchronized void append(byte[] chunk) {
            if (chunk == null || chunk.length == 0) {
                return;
            }
            byte[] merged = new byte[data.length + chunk.length];
            System.arraycopy(data, 0, merged, 0, data.length);
            System.arraycopy(chunk, 0, merged, data.length, chunk.length);
            data = merged;
        }

        synchronized void markComplete() {
            complete = true;
        }

        synchronized byte[] toByteArray() {
            return data;
        }
    }
}

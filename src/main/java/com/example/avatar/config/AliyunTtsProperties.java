package com.example.avatar.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "aliyun.tts")
public class AliyunTtsProperties {
    /**
        * TTS 接口 appKey，必填。
        */
    private String appKey;

    /**
        * 访问令牌 token，推荐通过鉴权接口定期刷新。
        */
    private String token;

    /**
        * 可选：自定义网关 URL，默认官方 wss 地址。
        */
    private String url = "";

    /**
     * 可选：声线/发音人（阿里云支持的 voice 名字），默认 xiaoyun。
     */
    private String voice = "sicheng";

    /**

    /**
        * 音频编码，默认 pcm。
        */
    private String format = "pcm";

    /**
        * 采样率，默认 16000。
        */
    private int sampleRate = 16000;

    public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getVoice() {
        return voice;
    }

    public void setVoice(String voice) {
        this.voice = voice;
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public int getSampleRate() {
        return sampleRate;
    }

    public void setSampleRate(int sampleRate) {
        this.sampleRate = sampleRate;
    }
}

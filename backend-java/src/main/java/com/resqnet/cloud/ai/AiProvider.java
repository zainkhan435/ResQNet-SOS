package com.resqnet.cloud.ai;

public interface AiProvider {
    String providerId();
    boolean isConfigured();
    String generate(String systemInstruction, String userPrompt) throws Exception;
}

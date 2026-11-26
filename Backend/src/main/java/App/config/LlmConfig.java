package App.config;

import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class LlmConfig {

    /** Any OpenAI-compatible endpoint; the default base URL is Groq's free tier. */
    @Bean
    public ChatLanguageModel chatModel(@Value("${lifesync.llm.base-url}") String baseUrl,
                                       @Value("${lifesync.llm.api-key}") String apiKey,
                                       @Value("${lifesync.llm.model}") String model) {
        return OpenAiChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(model)
                .temperature(0.2)
                .timeout(Duration.ofSeconds(30))
                .maxRetries(1)
                .build();
    }

    /** 20 messages of memory per owner; the least recently used owners are dropped past 500. */
    @Bean
    public ChatMemoryProvider chatMemoryProvider() {
        Map<Object, MessageWindowChatMemory> memories = Collections.synchronizedMap(
                new LinkedHashMap<>(16, 0.75f, true) {
                    @Override
                    protected boolean removeEldestEntry(Map.Entry<Object, MessageWindowChatMemory> eldest) {
                        return size() > 500;
                    }
                });
        return ownerId -> memories.computeIfAbsent(ownerId,
                id -> MessageWindowChatMemory.builder().id(id).maxMessages(20).build());
    }
}

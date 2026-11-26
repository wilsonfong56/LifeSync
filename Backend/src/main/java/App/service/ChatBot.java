package App.service;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

/** General conversation. Memory is kept per owner, so visitors never see each other's chat. */
@AiService(wiringMode = EXPLICIT, chatModel = "chatModel", chatMemoryProvider = "chatMemoryProvider")
public interface ChatBot {

    @SystemMessage("You are LifeSync, a friendly calendar assistant. Keep answers short and plain.")
    String chat(@MemoryId String ownerId, @UserMessage String userMessage);
}

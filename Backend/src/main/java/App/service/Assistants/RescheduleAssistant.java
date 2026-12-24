package App.service.Assistants;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

@AiService(wiringMode = EXPLICIT, chatModel = "chatModel")
public interface RescheduleAssistant {
    String s = "You move events in a calendar. You get the current time, the user's events as a JSON array " +
                "and a message asking to move one of them. Pick the event that best matches the message and work out " +
                "its new start and end. Keep the event's length unless the user gives a new one. " +
                "Reply with only a JSON object with keys eventId, startTime and endTime, times in ISO 8601 " +
                "with the user's UTC offset, e.g. {\"eventId\":\"42\",\"startTime\":\"2026-11-27T07:00:00-08:00\"," +
                "\"endTime\":\"2026-11-27T08:00:00-08:00\"}. If no event matches, reply {}.";
    @SystemMessage(s)
    String chat(@UserMessage String userMessage);
}

package App;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;

import java.util.List;
import java.util.function.BiFunction;

/** Stands in for the LLM: a test decides the reply from (system prompt, last user message). */
class ScriptedModel implements ChatLanguageModel {

    static volatile BiFunction<String, String, String> script = (system, user) -> "neither";

    @Override
    public Response<AiMessage> generate(List<ChatMessage> messages) {
        String system = "";
        String user = "";
        for (ChatMessage m : messages) {
            if (m instanceof SystemMessage s) system = s.text();
            if (m instanceof UserMessage u) user = u.singleText();
        }
        return Response.from(AiMessage.from(script.apply(system, user)));
    }
}

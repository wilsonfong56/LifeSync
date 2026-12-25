package App;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end API checks on H2 with the LLM assistants replaced by mocks. */
@SpringBootTest(properties = {"lifesync.limits.messages-per-hour=3", "lifesync.google.client-id=",
        "spring.main.allow-bean-definition-overriding=true"})
@AutoConfigureMockMvc
class LifeSyncApiTest {

    @Autowired MockMvc mvc;

    @TestConfiguration
    static class FakeLlm {
        @Bean
        ChatLanguageModel chatModel() {
            return new ScriptedModel();
        }
    }

    /** Replies by assistant, recognised from its system prompt. */
    private static void script(String intent, String creation, String deletion, String chat) {
        ScriptedModel.script = (system, user) -> {
            if (system.contains("determine if the user intends")) return intent;
            if (system.contains("parsing tool")) return creation;
            if (system.contains("list of events as a JSON array")) return deletion;
            if (system.contains("You move events")) return deletion;
            return chat;
        };
    }

    private String startDemo() throws Exception {
        String body = mvc.perform(post("/api/v1/session/demo").header("X-Timezone", "America/Los_Angeles")
                        .header("X-Forwarded-For", "10.0.0." + System.nanoTime() % 200))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonParser.parseString(body).getAsJsonObject().get("token").getAsString();
    }

    private JsonArray events(String token) throws Exception {
        String body = mvc.perform(get("/api/v1/event").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonParser.parseString(body).getAsJsonArray();
    }

    private String chat(String token, String message, int expectedStatus) throws Exception {
        JsonObject request = new JsonObject();
        request.addProperty("message", message);
        return mvc.perform(post("/api/v1/event/chat").header("Authorization", "Bearer " + token)
                        .header("X-Timezone", "America/Los_Angeles")
                        .header("X-Forwarded-For", "10.1.0." + token.hashCode() % 200)
                        .contentType(MediaType.APPLICATION_JSON).content(request.toString()))
                .andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
    }

    private JsonObject chatJson(String token, String message) throws Exception {
        return JsonParser.parseString(chat(token, message, 200)).getAsJsonObject();
    }

    private String apply(String token, JsonElement change, int expectedStatus) throws Exception {
        return mvc.perform(post("/api/v1/event/apply").header("Authorization", "Bearer " + token)
                        .header("X-Timezone", "America/Los_Angeles")
                        .contentType(MediaType.APPLICATION_JSON).content(change.toString()))
                .andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
    }

    private JsonObject applyOk(String token, JsonElement change) throws Exception {
        return JsonParser.parseString(apply(token, change, 200)).getAsJsonObject();
    }

    @Test
    void eachDemoGetsItsOwnSeededCalendar() throws Exception {
        String a = startDemo();
        String b = startDemo();
        assertThat(events(a)).hasSize(8);
        assertThat(events(b)).hasSize(8);
        String idA = events(a).get(0).getAsJsonObject().get("eventId").getAsString();
        for (var e : events(b)) {
            assertThat(e.getAsJsonObject().get("eventId").getAsString()).isNotEqualTo(idA);
        }
    }

    @Test
    void createIsProposedThenAppliedAndUndone() throws Exception {
        String a = startDemo();
        String b = startDemo();
        LocalDate tomorrow = LocalDate.now(ZoneId.of("America/Los_Angeles")).plusDays(1);
        script("create", "Sure! [{\"summary\":\"Piano lesson\",\"startTime\":\""
                + tomorrow + "T17:00:00-08:00\",\"endTime\":\"" + tomorrow + "T18:00:00-08:00\",\"isDynamic\":\"true\",\"priority\":\"4\"}]",
                "none", "n/a");

        JsonObject answer = chatJson(a, "Piano lesson tomorrow 5pm");
        assertThat(answer.get("reply").getAsString()).contains("Piano lesson");
        assertThat(events(a)).hasSize(8); // proposed, not saved

        JsonObject applied = applyOk(a, answer.get("proposal"));
        assertThat(applied.get("reply").getAsString()).startsWith("Added");
        assertThat(events(a)).hasSize(9);
        assertThat(events(b)).hasSize(8);

        applyOk(a, applied.get("undo"));
        assertThat(events(a)).hasSize(8);
    }

    @Test
    void cannotDeleteAnotherVisitorsEvent() throws Exception {
        String a = startDemo();
        String b = startDemo();
        String victimId = events(b).get(0).getAsJsonObject().get("eventId").getAsString();
        script("delete", "[]", victimId, "n/a"); // the model "picks" someone else's event

        assertThat(chat(a, "delete the standup", 200)).contains("couldn't find");
        assertThat(events(b)).hasSize(8);
        assertThat(events(a)).hasSize(8);
    }

    @Test
    void madeUpDemoTokensAreRefused() throws Exception {
        String real = startDemo();
        for (String forged : new String[] {
                "demo_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                real.substring(0, real.indexOf('.')) + ".AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                real + "x"}) {
            mvc.perform(get("/api/v1/event").header("Authorization", "Bearer " + forged))
                    .andExpect(status().isUnauthorized());
        }
        assertThat(events(real)).hasSize(8);
    }

    @Test
    void unknownPathsAre404NotErrors() throws Exception {
        mvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/event/apply")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void applyRefusesAnotherVisitorsEvent() throws Exception {
        String a = startDemo();
        String b = startDemo();
        String victimId = events(b).get(0).getAsJsonObject().get("eventId").getAsString();
        JsonObject forged = JsonParser.parseString("{\"kind\":\"delete\",\"events\":[{\"eventId\":\"" + victimId
                + "\",\"summary\":\"x\"}]}").getAsJsonObject();
        assertThat(apply(a, forged, 400)).contains("no longer in your calendar");
        JsonObject moveForged = JsonParser.parseString("{\"kind\":\"move\",\"events\":[{\"eventId\":\"" + victimId
                + "\",\"summary\":\"x\",\"startTime\":\"2030-01-01T07:00:00Z\",\"endTime\":\"2030-01-01T08:00:00Z\"}]}").getAsJsonObject();
        assertThat(apply(a, moveForged, 400)).contains("no longer in your calendar");
        assertThat(events(b)).hasSize(8);
    }

    @Test
    void deleteRemovesTheOwnersMatchingEvent() throws Exception {
        String a = startDemo();
        String id = events(a).get(0).getAsJsonObject().get("eventId").getAsString();
        script("delete", "[]", "\"" + id + "\"", "n/a");

        JsonObject answer = chatJson(a, "delete the standup");
        assertThat(answer.get("reply").getAsString()).startsWith("Delete");
        assertThat(events(a)).hasSize(8);
        JsonObject applied = applyOk(a, answer.get("proposal"));
        assertThat(events(a)).hasSize(7);
        applyOk(a, applied.get("undo"));
        assertThat(events(a)).hasSize(8);
    }

    @Test
    void rescheduleMovesTheEventWithoutDuplicating() throws Exception {
        String a = startDemo();
        var first = events(a).get(0).getAsJsonObject();
        String id = first.get("eventId").getAsString();
        String title = first.get("summary").getAsString();
        LocalDate friday = LocalDate.now(ZoneId.of("America/Los_Angeles")).plusDays(3);
        script("reschedule", "[]", "Here you go: {\"eventId\":\"" + id + "\",\"startTime\":\"" + friday
                + "T07:00:00-08:00\",\"endTime\":\"" + friday + "T08:00:00-08:00\"}", "n/a");

        JsonObject answer = chatJson(a, "move it to friday 7am");
        assertThat(answer.get("reply").getAsString()).startsWith("Move");
        assertThat(events(a).toString()).contains(id); // not moved until applied
        JsonObject applied = applyOk(a, answer.get("proposal"));
        assertThat(applied.get("reply").getAsString()).startsWith("Moved");
        JsonArray after = events(a);
        assertThat(after).hasSize(8);
        long sameTitle = 0;
        for (var e : after) {
            var o = e.getAsJsonObject();
            assertThat(o.get("eventId").getAsString()).isNotEqualTo(id);
            if (o.get("summary").getAsString().equals(title)) sameTitle++;
        }
        assertThat(sameTitle).isGreaterThanOrEqualTo(1);
        applyOk(a, applied.get("undo"));
        assertThat(events(a)).hasSize(8);
    }

    @Test
    void rescheduleRefusesAnotherVisitorsEvent() throws Exception {
        String a = startDemo();
        String b = startDemo();
        String victimId = events(b).get(0).getAsJsonObject().get("eventId").getAsString();
        script("reschedule", "[]", "{\"eventId\":\"" + victimId + "\",\"startTime\":\"2030-01-01T07:00:00Z\"}", "n/a");

        assertThat(chat(a, "move the standup", 200)).contains("couldn't find");
        assertThat(events(a)).hasSize(8);
        assertThat(events(b)).hasSize(8);
    }

    @Test
    void requestsWithoutSignInAreRefused() throws Exception {
        mvc.perform(get("/api/v1/event")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/event").header("Authorization", "Bearer ya29.some-google-token"))
                .andExpect(status().isUnauthorized()); // Google sign-in disabled in this test
    }

    @Test
    void messagesAreRateLimitedPerVisitor() throws Exception {
        String a = startDemo();
        script("neither", "[]", "none", "hi");
        chat(a, "hello", 200);
        chat(a, "hello", 200);
        chat(a, "hello", 200);
        assertThat(chat(a, "hello", 429)).contains("wait");
    }

    @Test
    void overlongMessagesAreRejected() throws Exception {
        assertThat(chat(startDemo(), "x".repeat(501), 400)).contains("500");
    }
}

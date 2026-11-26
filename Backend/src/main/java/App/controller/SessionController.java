package App.controller;

import App.auth.Owner;
import App.auth.OwnerResolver;
import App.service.DemoSeeder;
import App.service.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class SessionController {

    private final OwnerResolver owners;
    private final DemoSeeder seeder;
    private final RateLimiter limiter;

    public SessionController(OwnerResolver owners, DemoSeeder seeder, RateLimiter limiter) {
        this.owners = owners;
        this.seeder = seeder;
        this.limiter = limiter;
    }

    /** Lets the frontend wake a sleeping free server and learn which sign-in options exist. */
    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("ok", true, "googleSignIn", owners.googleEnabled());
    }

    /** Starts a private demo calendar, filled with a sample week. */
    @PostMapping("/v1/session/demo")
    public Map<String, String> startDemo(@RequestHeader(value = "X-Timezone", required = false) String timezone,
                                         HttpServletRequest http) {
        limiter.checkDemoSession(EventController.clientIp(http));
        String token = owners.newDemoToken();
        Owner owner = owners.resolve("Bearer " + token);
        seeder.seed(owner, EventController.zone(timezone));
        return Map.of("token", token);
    }
}

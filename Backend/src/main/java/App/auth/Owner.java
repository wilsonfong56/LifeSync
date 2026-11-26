package App.auth;

/**
 * Who a request is for. Demo owners keep events in the app database only; Google owners
 * also carry the access token used to reach their Google Calendar.
 */
public record Owner(String id, boolean demo, String googleAccessToken) {

    public static Owner demo(String id) {
        return new Owner(id, true, null);
    }

    public static Owner google(String id, String accessToken) {
        return new Owner(id, false, accessToken);
    }
}

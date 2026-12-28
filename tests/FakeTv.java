import se.navet.popup.HttpServer;

/** A pretend TV for testing on a PC: uses the real server from the app. */
public class FakeTv {
    public static void main(String[] args) throws Exception {
        new HttpServer(Integer.parseInt(args[0]), "TESTCODE", new HttpServer.Handler() {
            public String handle(String method, String path, String body) {
                System.out.println(path + " " + body.replace("\n", " "));
                if (path.equals("/info")) return "{\"device_id\":\"FAKE1\",\"name\":\"Fake\",\"dnd\":false}";
                if (path.equals("/notify") || path.equals("/dismiss") || path.equals("/settings")) return "{\"ok\":true}";
                return null;
            }
        }).start();
        System.out.println("ready");
    }
}

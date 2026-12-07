import bombastic.networking.*;
import java.util.List;
import java.util.concurrent.*;

public class NetworkTest {

    public static void main(String[] args) throws Exception {
        BlockingQueue<Message> inboxA = new LinkedBlockingQueue<>();
        BlockingQueue<Message> inboxB = new LinkedBlockingQueue<>();

        ChatClient a = new ChatClient(
                "Silas", "localhost", 8888,
                inboxA::add, System.err::println
        );

        ChatClient b = new ChatClient(
                "Ervin", "localhost", 8888,
                inboxB::add, System.err::println
        );

        try {
            a.start();

            expect(inboxA, MessageType.LOGIN_SUCCESS);
            expectUsers(inboxA, List.of("Silas"));

            b.start();

            expect(inboxB, MessageType.LOGIN_SUCCESS);
            expectUsers(inboxA, List.of("Silas", "Ervin"));
            expectUsers(inboxB, List.of("Silas", "Ervin"));

            a.sendChat("Hello from Silas");
            b.sendChat("Hello from Ervin");

            for (int i = 0; i < 2; i++) {
                Message first = expect(inboxA, MessageType.CHAT);
                Message second = expect(inboxB, MessageType.CHAT);

                if (!first.equals(second)) {
                    throw new AssertionError("Broadcast mismatch");
                }

                System.out.println(first.username() + ": " + first.text());
            }

            b.close();
            expectUsers(inboxA, List.of("Silas"));

            System.out.println("All networking checks passed.");

        } finally {
            a.close();
            b.close();
        }
    }

    private static Message expect(
            BlockingQueue<Message> inbox, MessageType type)
            throws InterruptedException {

        Message message = inbox.poll(5, TimeUnit.SECONDS);

        if (message == null || message.type() != type) {
            throw new AssertionError("Expected " + type + ", got " + message);
        }

        return message;
    }

    private static void expectUsers(
            BlockingQueue<Message> inbox, List<String> users)
            throws InterruptedException {

        if (!expect(inbox, MessageType.USER_LIST).users().equals(users)) {
            throw new AssertionError("Incorrect online users");
        }

        System.out.println("Online users: " + users);
    }
}
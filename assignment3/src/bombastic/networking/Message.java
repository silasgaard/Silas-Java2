package bombastic.networking;

import java.io.Serializable;
import java.util.List;

public record Message(
        MessageType type,
        String username,
        String text,
        List<String> users
) implements Serializable {

    private static final long serialVersionUID = 1L;

    public Message {
        users = List.copyOf(users);
    }
}
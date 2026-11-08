package org.example.protocol;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class Protocol {

    public static final ObjectMapper JSON = new ObjectMapper();

    private Protocol() {
    }

    public static ObjectNode response(boolean ok, String message) {
        ObjectNode n = JSON.createObjectNode();
        n.put("ok", ok);
        n.put("message", message);
        return n;
    }

    public static ObjectNode request(String op) {
        ObjectNode n = JSON.createObjectNode();
        n.put("op", op);
        return n;
    }
}

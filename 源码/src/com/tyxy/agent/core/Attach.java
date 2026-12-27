package com.tyxy.agent.core;

public final class Attach {

    private Attach() {
    }

    public static String onto(String res, String note) {
        if (note == null) {
            note = "";
        }
        if (note.length() == 0) {
            return res == null ? "" : res;
        }
        String body = res == null ? "" : res;
        String n = note.startsWith("\n") ? note : "\n" + note;
        int i = body.lastIndexOf("</result>");
        if (i >= 0) {
            return body.substring(0, i) + n + body.substring(i);
        }
        if (body.length() == 0) {
            return n.substring(1);
        }
        return body + n;
    }
}

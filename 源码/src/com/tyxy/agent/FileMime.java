package com.tyxy.agent;

public class FileMime {

    public static String of(String path) {
        String p = path == null ? "" : path.toLowerCase();
        int dot = p.lastIndexOf('.');
        String e = dot >= 0 ? p.substring(dot + 1) : "";
        if (e.equals("png")) {
            return "image/png";
        }
        if (e.equals("webp")) {
            return "image/webp";
        }
        if (e.equals("gif")) {
            return "image/gif";
        }
        if (e.equals("heic") || e.equals("heif")) {
            return "image/heic";
        }
        if (e.equals("bmp")) {
            return "image/bmp";
        }
        if (e.equals("jpg") || e.equals("jpeg")) {
            return "image/jpeg";
        }
        if (e.equals("pdf")) {
            return "application/pdf";
        }
        if (e.equals("txt") || e.equals("md") || e.equals("log") || e.equals("json") || e.equals("csv")) {
            return "text/plain";
        }
        if (e.equals("doc")) {
            return "application/msword";
        }
        if (e.equals("docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        if (e.equals("xls")) {
            return "application/vnd.ms-excel";
        }
        if (e.equals("xlsx")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        if (e.equals("ppt")) {
            return "application/vnd.ms-powerpoint";
        }
        if (e.equals("pptx")) {
            return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        }
        if (e.equals("zip")) {
            return "application/zip";
        }
        if (e.equals("apk")) {
            return "application/vnd.android.package-archive";
        }
        if (e.equals("mp4")) {
            return "video/mp4";
        }
        if (e.equals("mp3")) {
            return "audio/mpeg";
        }
        return "application/octet-stream";
    }

    public static boolean isImage(String mime) {
        return mime != null && mime.startsWith("image/");
    }
}

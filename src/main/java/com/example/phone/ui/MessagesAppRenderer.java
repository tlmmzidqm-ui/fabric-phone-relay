package com.example.phone.ui;

public class MessagesAppRenderer {
    public String sanitizePreview(String preview) {
        if (preview == null) {
            return "";
        }
        String trimmed = preview.trim();
        return trimmed.isEmpty() ? "No preview" : trimmed;
    }

    public int safePreviewLength(String preview) {
        return sanitizePreview(preview).length();
    }
}

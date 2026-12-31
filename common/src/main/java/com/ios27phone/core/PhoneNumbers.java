package com.ios27phone.core;

public final class PhoneNumbers {
    private PhoneNumbers() {}
    public static boolean valid(String value) { return value != null && value.matches("[0-9]{10}"); }
}

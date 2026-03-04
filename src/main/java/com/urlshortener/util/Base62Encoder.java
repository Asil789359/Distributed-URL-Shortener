package com.urlshortener.util;

import org.springframework.stereotype.Component;

/**
 * Base62 Encoder for converting large IDs to short alphanumeric strings
 * Uses: 0-9, a-z, A-Z (62 characters total)
 * Example: 9223372036854775807 -> "AzL8n0SQe"
 */
@Component
public class Base62Encoder {

    private static final String CHARSET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int BASE = CHARSET.length();

    /**
     * Converts a long ID to a Base62 string
     *
     * @param id The numeric ID to convert
     * @return Base62 encoded string
     */
    public String encode(long id) {
        if (id == 0) {
            return "0";
        }

        StringBuilder sb = new StringBuilder();
        long num = id;

        while (num > 0) {
            sb.append(CHARSET.charAt((int) (num % BASE)));
            num /= BASE;
        }

        return sb.reverse().toString();
    }

    /**
     * Converts a Base62 string back to a long ID
     *
     * @param encoded The Base62 encoded string
     * @return Numeric ID
     */
    public long decode(String encoded) {
        long result = 0;

        for (char c : encoded.toCharArray()) {
            int digit = CHARSET.indexOf(c);
            if (digit == -1) {
                throw new IllegalArgumentException("Invalid Base62 character: " + c);
            }
            result = result * BASE + digit;
        }

        return result;
    }

    /**
     * Validates if a string is valid Base62
     *
     * @param str The string to validate
     * @return true if valid Base62, false otherwise
     */
    public boolean isValid(String str) {
        if (str == null || str.isEmpty()) {
            return false;
        }
        for (char c : str.toCharArray()) {
            if (CHARSET.indexOf(c) == -1) {
                return false;
            }
        }
        return true;
    }
}

package com.homeification.service.shared;

import com.homeification.config.ApiErrors.Refused;
import java.util.regex.Pattern;

/** Checks and tidies what people type about themselves. Every form uses the same checks. */
public final class Details {

    private static final Pattern ZIP_CODE = Pattern.compile("[0-9]{5}");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s<>\"]+@[^@\\s<>\"]+\\.[^@\\s<>\".]+");

    private Details() {
    }

    public static String zipCode(String typed) {
        String zipCode = typed == null ? "" : typed.strip();
        if (!ZIP_CODE.matcher(zipCode).matches()) {
            throw new Refused("A zip code has five numbers, such as 17011.");
        }
        return zipCode;
    }

    public static String email(String typed) {
        String email = typed == null ? "" : typed.strip();
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new Refused("That doesn't look like an email address.");
        }
        return email;
    }

    /** A phone number is always saved as 717-555-0101, however it was typed. */
    public static String phone(String typed) {
        String digits = typed == null ? "" : typed.replaceAll("[^0-9]", "");
        if (digits.length() == 11 && digits.startsWith("1")) {
            digits = digits.substring(1);
        }
        if (digits.length() != 10) {
            throw new Refused("A phone number has ten numbers, such as 717-555-0101.");
        }
        return digits.substring(0, 3) + "-" + digits.substring(3, 6) + "-" + digits.substring(6);
    }

    /** A name with its spaces tidied. `which` finishes "Please type your …", such as "first name". */
    public static String name(String typed, String which, int longest) {
        String name = typed == null ? "" : String.join(" ", typed.strip().split("\\s+"));
        if (name.isEmpty()) {
            throw new Refused("Please type your " + which + ".");
        }
        if (name.length() > longest) {
            throw new Refused("Please keep your " + which + " under " + longest + " letters.");
        }
        return name;
    }
}

package com.dlsc.animatorfx.automation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Escapes native metadata for bounded approval-dialog display without changing stored values. */
public final class ApprovalText {

    private ApprovalText() {
    }

    public static String display(String value, int maximumUnits) {
        Objects.requireNonNull(value, "value");
        if (maximumUnits < 32) throw new IllegalArgumentException("Display limit must be at least 32 units");
        String marker = "… (" + value.length() + " UTF-16 units)";
        int contentLimit = maximumUnits - marker.length();
        StringBuilder safe = new StringBuilder(Math.min(maximumUnits, value.length()));
        int offset = 0;
        while (offset < value.length()) {
            int codePoint = value.codePointAt(offset);
            offset += Character.charCount(codePoint);
            String rendered = Character.isISOControl(codePoint)
                    ? String.format(Locale.ROOT, "\\u%04X", codePoint)
                    : new String(Character.toChars(codePoint));
            if (safe.length() + rendered.length() > contentLimit) {
                offset -= Character.charCount(codePoint);
                break;
            }
            safe.append(rendered);
        }
        if (offset < value.length()) safe.append(marker);
        return safe.toString();
    }

    public static List<String> boundedLines(List<String> values, int maximumLines,
                                            int maximumLineUnits, int maximumTotalUnits) {
        Objects.requireNonNull(values, "values");
        if (maximumLines < 1 || maximumLineUnits < 32 || maximumTotalUnits < maximumLineUnits) {
            throw new IllegalArgumentException("Invalid approval summary limits");
        }
        List<String> result = new ArrayList<>(Math.min(values.size(), maximumLines));
        int used = 0;
        int omitted = 0;
        for (int i = 0; i < values.size(); i++) {
            String line = display(Objects.requireNonNull(values.get(i), "summary line"), maximumLineUnits);
            if (line.isEmpty()) line = "(empty value)";
            boolean moreLines = i + 1 < values.size();
            if (result.size() >= maximumLines - (moreLines ? 1 : 0)
                    || used + line.length() > maximumTotalUnits - 80) {
                omitted = values.size() - i;
                break;
            }
            result.add(line);
            used += line.length();
        }
        if (omitted > 0) {
            String marker = "Additional approval details omitted: " + omitted;
            while (!result.isEmpty() && (result.size() >= maximumLines
                    || used + marker.length() > maximumTotalUnits)) {
                used -= result.removeLast().length();
                omitted++;
                marker = "Additional approval details omitted: " + omitted;
            }
            result.add(marker);
        }
        return List.copyOf(result);
    }

    /** Wraps substantive descriptions before applying the existing aggregate display limits. */
    public static List<String> approvalLines(List<String> values) {
        List<String> wrapped = new ArrayList<>();
        for (String value : values) {
            String safe = display(value, 4096);
            int start = 0;
            while (start < safe.length()) {
                int end = Math.min(start + 200, safe.length());
                if (end < safe.length()) {
                    int space = safe.lastIndexOf(' ', end);
                    if (space > start) end = space;
                    else if (Character.isHighSurrogate(safe.charAt(end - 1))) end--;
                }
                wrapped.add((start == 0 ? "" : "↳ ") + safe.substring(start, end));
                start = end;
                if (start < safe.length() && safe.charAt(start) == ' ') start++;
            }
        }
        return boundedLines(wrapped, 256, 256, 16 * 1024);
    }
}

package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;

import java.util.Optional;
import java.util.Set;

/** Shared slot name validation for the editor and automation. */
public final class SlotNames {
    private static final Set<String> RESERVED = Set.of("abstract", "assert", "boolean", "break", "byte", "case",
            "catch", "char", "class", "const", "continue", "default", "do", "double", "else", "enum", "extends",
            "final", "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "package", "private", "protected", "public", "return", "short",
            "static", "strictfp", "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try",
            "void", "volatile", "while", "true", "false", "null", "_");

    public static Optional<String> error(Animation animation, String name) {
        if (name == null || name.isEmpty()) return Optional.of("Enter a name.");
        if (!Character.isJavaIdentifierStart(name.charAt(0))
                || !name.chars().skip(1).allMatch(Character::isJavaIdentifierPart)) {
            return Optional.of("Not a Java identifier: use letters, digits and _ only, not starting with a digit.");
        }
        if (RESERVED.contains(name)) return Optional.of("“" + name + "” is a Java keyword.");
        if (LayerOperations.slotNames(animation).contains(name)) return Optional.of("A slot named “" + name + "” already exists.");
        return Optional.empty();
    }

    private SlotNames() {
    }
}

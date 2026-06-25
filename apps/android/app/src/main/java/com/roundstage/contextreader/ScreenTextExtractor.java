package com.roundstage.contextreader;

import android.view.accessibility.AccessibilityNodeInfo;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

final class ScreenTextExtractor {
    private static final int MAX_DEPTH = 24;
    private static final int MAX_NODES = 500;
    private static final int MAX_TEXT_CHARS = 6000;

    private int visitedNodes;
    private int charCount;
    private boolean sawPasswordNode;
    private final Set<String> lines = new LinkedHashSet<>();

    private ScreenTextExtractor() {
    }

    static ExtractionResult extract(AccessibilityNodeInfo root) {
        ScreenTextExtractor extractor = new ScreenTextExtractor();
        extractor.visit(root, 0);
        return new ExtractionResult(extractor.joinLines(), extractor.sawPasswordNode);
    }

    private void visit(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > MAX_DEPTH || visitedNodes >= MAX_NODES || charCount >= MAX_TEXT_CHARS) {
            return;
        }

        visitedNodes++;

        if (node.isPassword()) {
            sawPasswordNode = true;
            return;
        }

        if (node.isVisibleToUser()) {
            add(node.getText());
            add(node.getContentDescription());
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            try {
                visit(child, depth + 1);
            } finally {
                if (child != null) {
                    child.recycle();
                }
            }
        }
    }

    private void add(CharSequence value) {
        if (value == null || charCount >= MAX_TEXT_CHARS) {
            return;
        }

        String normalized = value.toString()
                .replaceAll("\\s+", " ")
                .trim();

        if (normalized.length() < 2 || looksLikeNoise(normalized)) {
            return;
        }

        int remaining = MAX_TEXT_CHARS - charCount;
        if (normalized.length() > remaining) {
            normalized = normalized.substring(0, remaining);
        }

        if (lines.add(normalized)) {
            charCount += normalized.length() + 1;
        }
    }

    private String joinLines() {
        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(line);
        }
        return builder.toString();
    }

    private boolean looksLikeNoise(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.equals("button")
                || lower.equals("image")
                || lower.equals("android")
                || lower.startsWith("com.");
    }

    static final class ExtractionResult {
        final String text;
        final boolean sawPasswordNode;

        ExtractionResult(String text, boolean sawPasswordNode) {
            this.text = text;
            this.sawPasswordNode = sawPasswordNode;
        }
    }
}

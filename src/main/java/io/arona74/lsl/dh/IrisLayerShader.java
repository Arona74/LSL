/*
 * Adapted from Geostep (verdantlayers) 1.3, MIT License, Copyright (c) 2026 Verdant Layers contributors.
 * The full license text is in compat/dh/DhLayerMesh.java and THIRD_PARTY_NOTICES.md.
 */
package io.arona74.lsl.dh;

import io.arona74.lsl.Lsl;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Iris's Distant Horizons terrain vertex shader, with the packed Y of exact layer heights decoded
 * (see DhLayerMesh.packVertexY).
 *
 * <p>Shader packs often snap positions to the block grid ({@code floor(position)} and the like) for
 * their effects; applied to a layer cap that would undo its fractional height. Such rounding of the
 * position is rewritten to round the whole-block part only and add the eighths back.
 */
public final class IrisLayerShader {
    private IrisLayerShader() {}

    private static final String MARKER = "/* lsl fractional DH input */";
    private static final Pattern POSITION = Pattern.compile("(_vert_position\\s*=\\s*)([^;]+)(;)");
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void\\s*)?\\)\\s*\\{");
    /** {@code [vecN] name[.swizzle] = expression;} (Bliss snaps with {@code vPos.xyz = floor(...)}). */
    private static final Pattern ASSIGNMENT = Pattern.compile(
        "(?<![\\w.])(?:(vec[34])\\s+)?([A-Za-z_]\\w*)(?:\\.([xyzw]{1,4}|[rgba]{1,4}))?\\s*=(?!=)\\s*([^;]+);");
    private static final Pattern GRID = Pattern.compile("\\b(floor|ceil|round|roundEven|trunc)\\s*\\(");
    private static final Pattern MATRIX = Pattern.compile("\\b\\w*(?:[Mm]atrix|[Pp]rojection|[Mm]odel[Vv]iew)\\w*\\b|\\btransform\\s*\\(");
    private static final Pattern VERTEX_POSITION_CALL = Pattern.compile("\\bgetVertexPosition\\s*\\(");
    /** Iris's DH vertex input is DH's own GL layout: uvec4 vPosition, the meta short in .a. */
    private static final String DECODED =
        "vec3(float(vPosition.x), " + DhLayerMesh.decodeY("vPosition", "vPosition.a") + ", float(vPosition.z))";

    public static String patch(String source) {
        if (source.contains(MARKER)) return source;

        Matcher matcher = POSITION.matcher(source);
        StringBuilder result = new StringBuilder();
        boolean patched = false;
        while (matcher.find()) {
            String expression = matcher.group(2);
            if (expression.contains("vPosition.xyz")) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(
                    matcher.group(1) + expression.replace("vPosition.xyz", DECODED) + matcher.group(3)));
                patched = true;
            }
        }
        if (!patched) {
            throw new IllegalStateException("LSL cannot read this Iris DH vertex format. "
                + "Set dh_exact_layers to false in config/lsl.json for this Iris version.");
        }
        matcher.appendTail(result);
        return MARKER + "\n" + preservePositionRounding(result.toString());
    }

    private static String preservePositionRounding(String source) {
        Matcher main = MAIN.matcher(source);
        if (!main.find()) return source;
        int begin = main.end();
        int end = closing(source, begin - 1, '{', '}');
        if (end < 0) throw new IllegalStateException("Incomplete Iris DH vertex main function");

        String body = source.substring(begin, end);
        Set<String> positions = new HashSet<>();
        positions.add("_vert_position");
        Map<String, String> types = new HashMap<>();
        types.put("_vert_position", "vec3");
        TreeSet<String> helpers = new TreeSet<>();
        Matcher statements = ASSIGNMENT.matcher(body);
        StringBuilder output = new StringBuilder();
        int fixes = 0;

        while (statements.find()) {
            String type = statements.group(1);
            String variable = statements.group(2);
            String swizzle = statements.group(3);
            String expression = statements.group(4);
            if (type != null) types.put(variable, type);

            // The value being assigned: its GLSL type and which of its components is the height.
            String vector;
            int yIndex;
            if (swizzle == null) {
                vector = types.get(variable);
                yIndex = 1;
            } else {
                vector = swizzle.length() == 1 ? "float" : "vec" + swizzle.length();
                yIndex = Math.max(swizzle.indexOf('y'), swizzle.indexOf('g'));
            }
            if (positions.contains(variable) && vector != null && yIndex >= 0) {
                Matcher calls = GRID.matcher(expression);
                StringBuilder rewritten = new StringBuilder();
                int cursor = 0;
                while (calls.find(cursor)) {
                    int close = closing(expression, calls.end() - 1, '(', ')');
                    if (close < 0) break;
                    String argument = expression.substring(calls.end(), close);
                    if (referencesPosition(argument, positions) && !MATRIX.matcher(argument).find()
                            && !argument.contains("*") && !argument.contains("/") && !GRID.matcher(argument).find()) {
                        helpers.add(calls.group(1) + ":" + vector + ":" + yIndex);
                        fixes++;
                        rewritten.append(expression, cursor, calls.start())
                            .append(helperName(calls.group(1), vector, yIndex))
                            .append('(').append(argument).append(')');
                    } else {
                        rewritten.append(expression, cursor, close + 1);
                    }
                    cursor = close + 1;
                }
                if (cursor > 0) expression = rewritten.append(expression.substring(cursor)).toString();
            }

            if (referencesPosition(expression, positions) && !MATRIX.matcher(expression).find()) {
                positions.add(variable);
            } else if (swizzle == null) {
                positions.remove(variable); // a swizzled write leaves the other components as they were
            }
            String replacement = statements.group().substring(0, statements.start(4) - statements.start()) + expression + ";";
            statements.appendReplacement(output, Matcher.quoteReplacement(replacement));
        }
        statements.appendTail(output);
        if (fixes == 0) return source;

        StringBuilder functions = new StringBuilder("\n// Keep fractional DH terrain heights through block-grid snapping.\n");
        for (String helper : helpers) {
            String[] parts = helper.split(":");
            String operation = parts[0];
            String vector = parts[1];
            int yIndex = Integer.parseInt(parts[2]);
            String offset;
            if (vector.equals("float")) {
                offset = "fraction";
            } else {
                int size = vector.charAt(3) - '0';
                StringBuilder components = new StringBuilder(vector).append('(');
                for (int c = 0; c < size; c++) {
                    if (c > 0) components.append(',');
                    components.append(c == yIndex ? "fraction" : "0.0");
                }
                offset = components.append(')').toString();
            }
            functions.append(vector).append(' ').append(helperName(operation, vector, yIndex))
                .append('(').append(vector).append(" value) {\n")
                .append(" float fraction=").append(DhLayerMesh.decodeFraction("vPosition", "vPosition.a")).append(";\n ")
                .append(vector).append(" offset=").append(offset).append(";\n")
                .append(" return ").append(operation).append("(value-offset)+offset;\n}\n");
        }
        Lsl.LOGGER.info("[LSL/DH] kept fractional layer heights through {} shader position rounding(s)", fixes);
        return source.substring(0, main.start()) + functions + source.substring(main.start(), begin) + output + source.substring(end);
    }

    /** e.g. lsl_floor3 (y is component 1, the usual case), lsl_floor2_0 for a {@code .yz} write. */
    private static String helperName(String operation, String vector, int yIndex) {
        String size = vector.equals("float") ? "1" : vector.substring(3);
        return "lsl_" + operation + size + (yIndex == 1 ? "" : "_" + yIndex);
    }

    private static boolean referencesPosition(String expression, Set<String> positions) {
        if (VERTEX_POSITION_CALL.matcher(expression).find()) return true;
        for (String position : positions) {
            if (Pattern.compile("\\b" + Pattern.quote(position) + "\\b").matcher(expression).find()) return true;
        }
        return false;
    }

    private static int closing(String text, int open, char left, char right) {
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == left) depth++;
            else if (c == right && --depth == 0) return i;
        }
        return -1;
    }
}

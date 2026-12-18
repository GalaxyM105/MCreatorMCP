package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.ui.MCreator;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Strict Wavefront-OBJ-to-simple-cuboid conversion that delegates canonical storage,
 * generated-resource creation, binding, and rollback to the JSON model bridge.
 */
final class BridgeObjModel {

    private static final Pattern TEXTURE_KEY = Pattern.compile("[a-z0-9_]+");
    private static final String[] DIRECTION_ORDER = { "up", "down", "north", "south", "east", "west" };
    private static final int MAX_SOURCE_BYTES = 1024 * 1024;
    private static final int MAX_LINES = 65536;
    private static final int MAX_VERTICES = 4096;
    private static final int MAX_TEXTURE_COORDS = 4096;
    private static final int MAX_NORMALS = 4096;
    private static final int MAX_FACES = 4096;
    private static final int MAX_FACE_VERTICES = 8;
    private static final int MAX_TEXTURES = 64;
    private static final double MIN_AXIS_WIDTH = 0.001;

    private BridgeObjModel() {
    }

    static Map<String, Object> convertObjModel(MCreator mcreator, ConvertObjModelTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        String modelName = BridgeJsonModel.normalizeModelName(input.name);
        Set<String> textureKeys = validateTextureInputs(input.textures);
        String textureVariable = normalizeTextureVariable(input.textureVariable, textureKeys);

        File source = resolveSourceFile(mcreator, input.sourcePath);
        ObjData obj = parseObj(source);
        CuboidConversion cuboid = convertToCuboid(obj, textureVariable);

        CreateJsonModelTool.Args conversion = new CreateJsonModelTool.Args();
        conversion.name = modelName;
        conversion.parent = input.parent == null || input.parent.isBlank() ? "block/block"
                : BridgeJsonModel.normalizeParent(input.parent);
        conversion.textures = input.textures;
        conversion.elements = List.of(cuboid.element);
        conversion.bindElementName = input.bindElementName;

        Map<String, Object> result = BridgeJsonModel.createJsonModel(mcreator, conversion);
        result.put("converted", true);
        result.put("sourcePath", source.getAbsolutePath());
        result.put("sourceVertexCount", obj.vertices.size());
        result.put("sourceTextureCoordinateCount", obj.textureCoords.size());
        result.put("sourceNormalCount", obj.normals.size());
        result.put("sourceFaceCount", obj.faces.size());
        result.put("texturedFaceCount", cuboid.texturedFaceCount);
        result.put("emittedFaceCount", cuboid.element.faces.size());
        result.put("textureVariable", textureVariable);
        result.put("parent", conversion.parent);
        return result;
    }

    static ObjInspection inspectObjModel(File source) throws Exception {
        ObjData obj = parseObj(source);
        boolean cuboidConversionCompatible = true;
        String cuboidConversionIssue = null;
        int convertibleFaceCount = 0;
        int emittedFaceCount = 0;
        try {
            CuboidConversion conversion = convertToCuboid(obj, "all");
            convertibleFaceCount = conversion.texturedFaceCount;
            emittedFaceCount = conversion.element.faces.size();
        } catch (IllegalArgumentException e) {
            cuboidConversionCompatible = false;
            cuboidConversionIssue = e.getMessage();
        }
        return new ObjInspection(obj.vertices.size(), obj.textureCoords.size(), obj.normals.size(), obj.faces.size(),
                cuboidConversionCompatible, cuboidConversionIssue, convertibleFaceCount, emittedFaceCount);
    }

    record ObjInspection(int vertexCount, int textureCoordinateCount, int normalCount, int faceCount,
            boolean cuboidConversionCompatible, String cuboidConversionIssue, int convertibleFaceCount,
            int emittedFaceCount) {
    }

    private static Set<String> validateTextureInputs(Map<String, String> textures) {
        if (textures == null || textures.isEmpty())
            throw new IllegalArgumentException("textures must define at least one texture variable");
        if (textures.size() > MAX_TEXTURES)
            throw new IllegalArgumentException("textures must not contain more than 64 entries");
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : textures.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim();
            if (!TEXTURE_KEY.matcher(key).matches())
                throw new IllegalArgumentException("textures key must use lowercase letters, digits, or '_': " + key);
            if (!keys.add(key))
                throw new IllegalArgumentException("textures contains duplicate normalized key: " + key);
            BridgeJsonModel.normalizeTextureName(entry.getValue());
        }
        return keys;
    }

    private static String normalizeTextureVariable(String raw, Set<String> textureKeys) {
        String key = raw == null || raw.isBlank() ? "all" : raw.trim();
        if (!TEXTURE_KEY.matcher(key).matches())
            throw new IllegalArgumentException("textureVariable must use lowercase letters, digits, or '_'");
        if (!textureKeys.contains(key))
            throw new IllegalArgumentException("textureVariable " + key + " must be defined in textures");
        return key;
    }

    private static File resolveSourceFile(MCreator mcreator, String rawPath) {
        if (rawPath == null || rawPath.isBlank())
            throw new IllegalArgumentException("sourcePath must not be empty");
        File source = new File(rawPath.trim());
        if (!source.isAbsolute())
            source = new File(mcreator.getWorkspace().getWorkspaceFolder(), rawPath.trim());
        source = source.getAbsoluteFile();
        if (!source.getName().toLowerCase(Locale.ROOT).endsWith(".obj"))
            throw new IllegalArgumentException("OBJ source file must use .obj extension: " + source.getAbsolutePath());
        if (!source.isFile())
            throw new IllegalArgumentException("OBJ source file not found: " + source.getAbsolutePath());
        if (!source.canRead())
            throw new IllegalArgumentException("OBJ source file is not readable: " + source.getAbsolutePath());
        if (source.length() <= 0)
            throw new IllegalArgumentException("OBJ source file is empty: " + source.getAbsolutePath());
        if (source.length() > MAX_SOURCE_BYTES)
            throw new IllegalArgumentException("OBJ source file exceeds 1 MiB");
        return source;
    }

    private static ObjData parseObj(File source) throws Exception {
        ObjData obj = new ObjData();
        List<String> physicalLines = Files.readAllLines(source.toPath(), StandardCharsets.UTF_8);
        if (physicalLines.size() > MAX_LINES)
            throw new IllegalArgumentException("OBJ source must not contain more than 65536 lines");
        List<LogicalLine> lines = joinContinuedLines(physicalLines);
        IndexTotals totals = countIndexTotals(lines);
        for (LogicalLine logicalLine : lines) {
            int lineNumber = logicalLine.lineNumber();
            String line = logicalLine.text().trim();
            if (line.isEmpty() || line.startsWith("#"))
                continue;
            String[] parts = line.split("\\s+");
            switch (parts[0]) {
            case "v" -> {
                requireCount(obj.vertices, MAX_VERTICES, "vertices", lineNumber);
                if (parts.length < 4 || parts.length > 5)
                    throw malformed(lineNumber, "v requires exactly three coordinates with optional homogeneous w");
                if (parts.length == 5 && finite(parts[4], lineNumber, "v.w") != 1.0)
                    throw malformed(lineNumber, "v homogeneous w values other than 1.0 are not supported");
                obj.vertices.add(new double[] { finite(parts[1], lineNumber, "v.x"),
                        finite(parts[2], lineNumber, "v.y"), finite(parts[3], lineNumber, "v.z") });
            }
            case "vt" -> {
                requireCount(obj.textureCoords, MAX_TEXTURE_COORDS, "texture coordinates", lineNumber);
                if (parts.length < 3 || parts.length > 4)
                    throw malformed(lineNumber, "vt requires exactly two coordinates with optional w");
                if (parts.length == 4)
                    finite(parts[3], lineNumber, "vt.w");
                obj.textureCoords.add(new double[] { finite(parts[1], lineNumber, "vt.u"),
                        finite(parts[2], lineNumber, "vt.v") });
            }
            case "vn" -> {
                requireCount(obj.normals, MAX_NORMALS, "normals", lineNumber);
                if (parts.length != 4)
                    throw malformed(lineNumber, "vn requires exactly three coordinates");
                obj.normals.add(new double[] { finite(parts[1], lineNumber, "vn.x"),
                        finite(parts[2], lineNumber, "vn.y"), finite(parts[3], lineNumber, "vn.z") });
            }
            case "f" -> {
                requireCount(obj.faces, MAX_FACES, "faces", lineNumber);
                int vertexCount = parts.length - 1;
                if (vertexCount < 3 || vertexCount > MAX_FACE_VERTICES)
                    throw malformed(lineNumber, "f requires between 3 and 8 vertex references");
                List<FaceVertex> face = new ArrayList<>();
                for (int i = 1; i < parts.length; i++)
                    face.add(parseFaceVertex(parts[i], obj, totals, lineNumber));
                obj.faces.add(face);
            }
            default -> {
                // Object/group/material and other Wavefront directives do not affect cuboid conversion.
            }
            }
        }
        if (obj.vertices.isEmpty())
            throw new IllegalArgumentException("OBJ source contains no vertices");
        if (obj.faces.isEmpty())
            throw new IllegalArgumentException("OBJ source contains no faces");
        return obj;
    }

    private static List<LogicalLine> joinContinuedLines(List<String> physicalLines) {
        List<LogicalLine> logicalLines = new ArrayList<>();
        StringBuilder current = null;
        for (int i = 0; i < physicalLines.size(); i++) {
            String raw = physicalLines.get(i);
            String trailingTrimmed = raw.stripTrailing();
            boolean comment = trailingTrimmed.stripLeading().startsWith("#");
            boolean continued = !comment && trailingTrimmed.endsWith("\\");
            String piece = continued ? trailingTrimmed.substring(0, trailingTrimmed.length() - 1) : raw;
            if (current == null)
                current = new StringBuilder();
            current.append(piece);
            if (!continued) {
                logicalLines.add(new LogicalLine(current.toString(), i + 1));
                current = null;
            }
        }
        if (current != null)
            throw new IllegalArgumentException("OBJ line " + physicalLines.size() + ": line continuation has no following line");
        return logicalLines;
    }

    private static IndexTotals countIndexTotals(List<LogicalLine> lines) {
        int vertices = 0;
        int textureCoords = 0;
        int normals = 0;
        for (LogicalLine rawLine : lines) {
            String line = rawLine.text().trim();
            if (line.isEmpty() || line.startsWith("#"))
                continue;
            String command = line.split("\\s+", 2)[0];
            if ("v".equals(command))
                vertices++;
            else if ("vt".equals(command))
                textureCoords++;
            else if ("vn".equals(command))
                normals++;
        }
        return new IndexTotals(vertices, textureCoords, normals);
    }

    private static void requireCount(List<?> list, int max, String label, int lineNumber) {
        if (list.size() >= max)
            throw malformed(lineNumber, "OBJ source must not contain more than " + max + " " + label);
    }

    private static IllegalArgumentException malformed(int lineNumber, String message) {
        return new IllegalArgumentException("OBJ line " + lineNumber + ": " + message);
    }

    private static double finite(String raw, int lineNumber, String label) {
        final double value;
        try {
            value = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            throw malformed(lineNumber, label + " must be numeric");
        }
        if (!Double.isFinite(value))
            throw malformed(lineNumber, label + " must be finite");
        return value;
    }

    private static FaceVertex parseFaceVertex(String token, ObjData obj, IndexTotals totals, int lineNumber) {
        String[] references = token.split("/", -1);
        if (references.length > 3 || references[0].isEmpty())
            throw malformed(lineNumber, "face vertex reference must use v, v/vt, v//vn, or v/vt/vn syntax");
        int vertex = resolveIndex(references[0], obj.vertices.size(), totals.vertices(), "vertex", lineNumber);
        int texture = references.length > 1 && !references[1].isEmpty()
                ? resolveIndex(references[1], obj.textureCoords.size(), totals.textureCoords(), "texture coordinate", lineNumber) : -1;
        int normal = references.length > 2 && !references[2].isEmpty()
                ? resolveIndex(references[2], obj.normals.size(), totals.normals(), "normal", lineNumber) : -1;
        return new FaceVertex(vertex, texture, normal);
    }

    private static int resolveIndex(String raw, int currentCount, int totalCount, String label, int lineNumber) {
        final int parsed;
        try {
            parsed = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw malformed(lineNumber, label + " index must be an integer");
        }
        if (parsed == 0)
            throw malformed(lineNumber, label + " index must not be zero");
        int resolved = parsed > 0 ? parsed - 1 : currentCount + parsed;
        int limit = parsed > 0 ? totalCount : currentCount;
        if (resolved < 0 || resolved >= limit)
            throw malformed(lineNumber, label + " index is out of range");
        return resolved;
    }

    private static CuboidConversion convertToCuboid(ObjData obj, String textureVariable) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (double[] vertex : obj.vertices) {
            minX = Math.min(minX, vertex[0]);
            minY = Math.min(minY, vertex[1]);
            minZ = Math.min(minZ, vertex[2]);
            maxX = Math.max(maxX, vertex[0]);
            maxY = Math.max(maxY, vertex[1]);
            maxZ = Math.max(maxZ, vertex[2]);
        }
        if (maxX - minX < MIN_AXIS_WIDTH || maxY - minY < MIN_AXIS_WIDTH || maxZ - minZ < MIN_AXIS_WIDTH)
            throw new IllegalArgumentException("OBJ bounds are flat; conversion requires non-zero width, height, and depth");

        List<Double> from = List.of(minX * 16.0, minY * 16.0, minZ * 16.0);
        List<Double> to = List.of(maxX * 16.0, maxY * 16.0, maxZ * 16.0);
        for (int axis = 0; axis < 3; axis++) {
            if (from.get(axis) < -16.0 || from.get(axis) > 32.0 || to.get(axis) < -16.0 || to.get(axis) > 32.0)
                throw new IllegalArgumentException(
                        "OBJ bounds scale outside the vanilla cuboid range of -16 to 32 model units");
        }

        Map<String, UvAccumulator> directionUv = new LinkedHashMap<>();
        int texturedFaceCount = 0;
        for (int faceIndex = 0; faceIndex < obj.faces.size(); faceIndex++) {
            List<BridgeObjModel.FaceVertex> face = obj.faces.get(faceIndex);
            double[] normal = geometricNormal(face, obj.vertices, faceIndex);
            String direction = classifyNormal(normal);
            UvAccumulator accumulator = directionUv.computeIfAbsent(direction, key -> new UvAccumulator());
            int texturedVertices = 0;
            for (FaceVertex vertex : face) {
                if (vertex.texture >= 0)
                    texturedVertices++;
            }
            if (texturedVertices > 0 && texturedVertices < face.size())
                throw new IllegalArgumentException("OBJ face " + (faceIndex + 1)
                        + " mixes texture-coordinate and untextured vertex references");
            if (texturedVertices == face.size()) {
                double minU = Double.POSITIVE_INFINITY, minV = Double.POSITIVE_INFINITY;
                double maxU = Double.NEGATIVE_INFINITY, maxV = Double.NEGATIVE_INFINITY;
                for (FaceVertex vertex : face) {
                    double[] uv = obj.textureCoords.get(vertex.texture);
                    minU = Math.min(minU, uv[0]);
                    minV = Math.min(minV, uv[1]);
                    maxU = Math.max(maxU, uv[0]);
                    maxV = Math.max(maxV, uv[1]);
                }
                if (!(maxU > minU) || !(maxV > minV))
                    throw new IllegalArgumentException("OBJ face " + (faceIndex + 1) + " has degenerate UV bounds");
                for (FaceVertex vertex : face) {
                    double[] uv = obj.textureCoords.get(vertex.texture);
                    accumulator.add(uv[0], uv[1]);
                }
                texturedFaceCount++;
            }
        }
        if (directionUv.isEmpty())
            throw new IllegalArgumentException("OBJ source does not contain any convertible directional faces");

        CreateJsonModelTool.CuboidDefinition element = new CreateJsonModelTool.CuboidDefinition();
        element.from = from;
        element.to = to;
        element.faces = new ArrayList<>();
        for (String direction : DIRECTION_ORDER) {
            UvAccumulator accumulator = directionUv.get(direction);
            if (accumulator == null)
                continue;
            CreateJsonModelTool.FaceDefinition face = new CreateJsonModelTool.FaceDefinition();
            face.direction = direction;
            face.texture = textureVariable;
            face.uv = accumulator.toModelUv(direction);
            element.faces.add(face);
        }
        return new CuboidConversion(element, texturedFaceCount);
    }

    private static double[] geometricNormal(List<FaceVertex> face, List<double[]> vertices, int faceIndex) {
        double[] normal = new double[3];
        for (int i = 0; i < face.size(); i++) {
            double[] current = vertices.get(face.get(i).vertex);
            double[] next = vertices.get(face.get((i + 1) % face.size()).vertex);
            normal[0] += (current[1] - next[1]) * (current[2] + next[2]);
            normal[1] += (current[2] - next[2]) * (current[0] + next[0]);
            normal[2] += (current[0] - next[0]) * (current[1] + next[1]);
        }
        double length = Math.sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2]);
        if (!Double.isFinite(length) || length < 1.0e-8)
            throw new IllegalArgumentException("OBJ face " + (faceIndex + 1) + " is degenerate");
        return new double[] { normal[0] / length, normal[1] / length, normal[2] / length };
    }

    private static String classifyNormal(double[] normal) {
        double ax = Math.abs(normal[0]), ay = Math.abs(normal[1]), az = Math.abs(normal[2]);
        if (ax >= ay && ax >= az)
            return normal[0] > 0 ? "east" : "west";
        if (ay >= ax && ay >= az)
            return normal[1] > 0 ? "up" : "down";
        return normal[2] > 0 ? "south" : "north";
    }

    private static final class ObjData {
        final List<double[]> vertices = new ArrayList<>();
        final List<double[]> textureCoords = new ArrayList<>();
        final List<double[]> normals = new ArrayList<>();
        final List<List<FaceVertex>> faces = new ArrayList<>();
    }

    private record FaceVertex(int vertex, int texture, int normal) {
    }

    private record IndexTotals(int vertices, int textureCoords, int normals) {
    }

    private record LogicalLine(String text, int lineNumber) {
    }

    private record CuboidConversion(CreateJsonModelTool.CuboidDefinition element, int texturedFaceCount) {
    }

    private static final class UvAccumulator {
        double minU = Double.POSITIVE_INFINITY;
        double minV = Double.POSITIVE_INFINITY;
        double maxU = Double.NEGATIVE_INFINITY;
        double maxV = Double.NEGATIVE_INFINITY;

        void add(double u, double v) {
            minU = Math.min(minU, u);
            minV = Math.min(minV, v);
            maxU = Math.max(maxU, u);
            maxV = Math.max(maxV, v);
        }

        List<Double> toModelUv(String direction) {
            if (minU == Double.POSITIVE_INFINITY)
                return List.of(0.0, 0.0, 16.0, 16.0);
            double x1 = minU * 16.0;
            double y1 = (1.0 - maxV) * 16.0;
            double x2 = maxU * 16.0;
            double y2 = (1.0 - minV) * 16.0;
            if (x1 < 0.0 || y1 < 0.0 || x2 > 16.0 || y2 > 16.0)
                throw new IllegalArgumentException("OBJ texture coordinates for " + direction
                        + " scale outside vanilla UV range 0 to 16; tiled UVs are not supported");
            if (!(x2 > x1) || !(y2 > y1))
                throw new IllegalArgumentException("OBJ texture coordinates for " + direction + " have degenerate UV bounds");
            return List.of(x1, y1, x2, y2);
        }
    }
}

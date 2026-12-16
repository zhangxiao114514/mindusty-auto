package com.example.mindustry.autoplan.io;

import com.example.mindustry.autoplan.planner.Blueprint;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 蓝图分享编码：压缩 + Base64，生成紧凑字符串可在聊天中传递。
 * 格式：APBP1:<base64(gzip(json))>
 * 版本前缀 APBP1 便于未来扩展。
 */
public class BlueprintShare {
    private static final String PREFIX = "APBP1:";
    private static final int MAX_CHAT_LENGTH = 256; // Mindustry 聊天消息长度限制参考

    /**
     * 将蓝图编码为分享字符串。
     * 返回 null 表示编码失败。
     */
    public static String encode(Blueprint bp) {
        if (bp == null) {
            return null;
        }
        try {
            // 手工生成紧凑 JSON
            String json = toCompactJson(bp);
            byte[] compressed = gzipCompress(json.getBytes("UTF-8"));
            String base64 = base64Encode(compressed);
            String result = PREFIX + base64;
            
            // 如果太长，尝试更紧凑的表示
            if (result.length() > MAX_CHAT_LENGTH) {
                String miniJson = toMiniJson(bp);
                compressed = gzipCompress(miniJson.getBytes("UTF-8"));
                base64 = base64Encode(compressed);
                result = PREFIX + base64;
            }
            return result;
        } catch (Exception e) {
            System.err.println("[AutoPlanner] 蓝图编码失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 从分享字符串解码蓝图。
     * 返回 null 表示解码失败。
     */
    public static Blueprint decode(String shareCode) {
        if (shareCode == null || !shareCode.startsWith(PREFIX)) {
            return null;
        }
        try {
            String base64 = shareCode.substring(PREFIX.length());
            byte[] compressed = base64Decode(base64);
            byte[] jsonBytes = gzipDecompress(compressed);
            String json = new String(jsonBytes, "UTF-8");
            return parseJson(json);
        } catch (Exception e) {
            System.err.println("[AutoPlanner] 蓝图解码失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 验证分享码格式是否正确。
     */
    public static boolean isValidShareCode(String code) {
        return code != null && code.startsWith(PREFIX) && code.length() > PREFIX.length();
    }

    // 紧凑 JSON：仅保留必要字段，无空格
    private static String toCompactJson(Blueprint bp) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"n\":\"").append(escape(bp.name())).append("\"");
        sb.append(",\"w\":").append(bp.width());
        sb.append(",\"h\":").append(bp.height());
        sb.append(",\"t\":[");
        for (int i = 0; i < bp.entries().size(); i++) {
            Blueprint.Entry e = bp.entries().get(i);
            sb.append("{\"x\":").append(e.dx).append(",\"y\":").append(e.dy)
              .append(",\"b\":\"").append(escape(e.blockId)).append("\"")
              .append(",\"r\":").append(e.rotation).append("}");
            if (i < bp.entries().size() - 1) sb.append(",");
        }
        sb.append("]}");
        return sb.toString();
    }

    // 超紧凑 JSON：使用数组而非对象，字段名单字母
    private static String toMiniJson(Blueprint bp) {
        StringBuilder sb = new StringBuilder();
        sb.append("[\"").append(escape(bp.name())).append("\",")
          .append(bp.width()).append(",").append(bp.height()).append(",[");
        for (int i = 0; i < bp.entries().size(); i++) {
            Blueprint.Entry e = bp.entries().get(i);
            sb.append("[").append(e.dx).append(",").append(e.dy)
              .append(",\"").append(escape(e.blockId)).append("\",")
              .append(e.rotation).append("]");
            if (i < bp.entries().size() - 1) sb.append(",");
        }
        sb.append("]]");
        return sb.toString();
    }

    private static Blueprint parseJson(String json) {
        try {
            // 尝试解析紧凑格式
            if (json.startsWith("[")) {
                return parseMiniJson(json);
            }
            return parseCompactJson(json);
        } catch (Exception e) {
            System.err.println("[AutoPlanner] 解析分享码 JSON 失败: " + e.getMessage());
            return null;
        }
    }

    private static Blueprint parseCompactJson(String json) {
        int nameStart = json.indexOf("\"n\":\"") + 5;
        int nameEnd = json.indexOf("\"", nameStart);
        String name = unescape(json.substring(nameStart, nameEnd));

        int wStart = json.indexOf("\"w\":") + 4;
        int wEnd = findNumberEnd(json, wStart);
        int width = Integer.parseInt(json.substring(wStart, wEnd));

        int hStart = json.indexOf("\"h\":") + 4;
        int hEnd = findNumberEnd(json, hStart);
        int height = Integer.parseInt(json.substring(hStart, hEnd));

        int tilesStart = json.indexOf("\"t\":[") + 5;
        int tilesEnd = json.lastIndexOf("]");
        String tilesJson = json.substring(tilesStart, tilesEnd);

        java.util.List<Blueprint.Entry> entries = new java.util.ArrayList<Blueprint.Entry>();
        String[] parts = tilesJson.split("\\}");
        for (String part : parts) {
            if (part.trim().isEmpty() || part.trim().equals(",") || part.trim().equals("[")) continue;
            int x = extractInt(part, "\"x\":");
            int y = extractInt(part, "\"y\":");
            int bStart = part.indexOf("\"b\":\"") + 5;
            int bEnd = part.indexOf("\"", bStart);
            String blockId = unescape(part.substring(bStart, bEnd));
            int r = extractInt(part, "\"r\":");
            entries.add(new Blueprint.Entry(x, y, blockId, r));
        }
        return new Blueprint(name, width, height, entries);
    }

    private static Blueprint parseMiniJson(String json) {
        // 格式: ["name",w,h,[[x,y,"block",r],...]]
        String trimmed = json.trim();
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
            return null;
        }
        String inner = trimmed.substring(1, trimmed.length() - 1);
        
        // 解析顶层数组元素
        java.util.List<String> topLevel = splitTopLevel(inner);
        if (topLevel.size() < 4) return null;
        
        String name = unescape(topLevel.get(0));
        int width = Integer.parseInt(topLevel.get(1).trim());
        int height = Integer.parseInt(topLevel.get(2).trim());
        String tilesArray = topLevel.get(3).trim();
        
        java.util.List<Blueprint.Entry> entries = new java.util.ArrayList<Blueprint.Entry>();
        if (tilesArray.startsWith("[") && tilesArray.endsWith("]")) {
            String tilesInner = tilesArray.substring(1, tilesArray.length() - 1);
            java.util.List<String> tileEntries = splitTopLevel(tilesInner);
            for (String tile : tileEntries) {
                tile = tile.trim();
                if (tile.startsWith("[") && tile.endsWith("]")) {
                    String tileInner = tile.substring(1, tile.length() - 1);
                    java.util.List<String> fields = splitTopLevel(tileInner);
                    if (fields.size() >= 4) {
                        int x = Integer.parseInt(fields.get(0).trim());
                        int y = Integer.parseInt(fields.get(1).trim());
                        String blockId = unescape(fields.get(2));
                        int r = Integer.parseInt(fields.get(3).trim());
                        entries.add(new Blueprint.Entry(x, y, blockId, r));
                    }
                }
            }
        }
        return new Blueprint(name, width, height, entries);
    }

    private static java.util.List<String> splitTopLevel(String s) {
        java.util.List<String> result = new java.util.ArrayList<String>();
        StringBuilder current = new StringBuilder();
        int depth = 0;
        boolean inString = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\"' && (i == 0 || s.charAt(i-1) != '\\')) {
                inString = !inString;
            }
            if (!inString) {
                if (c == '[' || c == '{') depth++;
                else if (c == ']' || c == '}') depth--;
            }
            if (c == ',' && depth == 0 && !inString) {
                result.add(current.toString());
                current = new StringBuilder();
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) result.add(current.toString());
        return result;
    }

    private static int findNumberEnd(String s, int start) {
        int i = start;
        while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '-')) i++;
        return i;
    }

    private static int extractInt(String json, String key) {
        int idx = json.indexOf(key);
        if (idx < 0) return 0;
        int start = idx + key.length();
        while (start < json.length() && (json.charAt(start) == ' ' || json.charAt(start) == '"')) start++;
        int end = start;
        while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-')) end++;
        try {
            return Integer.parseInt(json.substring(start, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String unescape(String s) {
        if (s == null) return "";
        // 简单处理转义
        return s.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    // 简易 Base64 实现（无外部依赖）
    private static final String BASE64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    
    private static String base64Encode(byte[] data) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < data.length) {
            int b1 = data[i++] & 0xFF;
            int b2 = (i < data.length) ? data[i++] & 0xFF : 0;
            int b3 = (i < data.length) ? data[i++] & 0xFF : 0;
            
            int triple = (b1 << 16) | (b2 << 8) | b3;
            
            sb.append(BASE64_CHARS.charAt((triple >> 18) & 0x3F));
            sb.append(BASE64_CHARS.charAt((triple >> 12) & 0x3F));
            sb.append(BASE64_CHARS.charAt((triple >> 6) & 0x3F));
            sb.append(BASE64_CHARS.charAt(triple & 0x3F));
        }
        // 处理 padding
        int mod = data.length % 3;
        if (mod == 1) {
            sb.setLength(sb.length() - 2);
            sb.append("==");
        } else if (mod == 2) {
            sb.setLength(sb.length() - 1);
            sb.append("=");
        }
        return sb.toString();
    }

    private static byte[] base64Decode(String s) {
        s = s.replaceAll("[^A-Za-z0-9+/=]", "");
        int pad = 0;
        if (s.endsWith("==")) pad = 2;
        else if (s.endsWith("=")) pad = 1;
        s = s.replace("=", "");
        
        byte[] result = new byte[(s.length() * 3) / 4 - pad];
        int ri = 0;
        for (int i = 0; i < s.length(); i += 4) {
            int c1 = BASE64_CHARS.indexOf(s.charAt(i));
            int c2 = BASE64_CHARS.indexOf(s.charAt(i + 1));
            int c3 = (i + 2 < s.length()) ? BASE64_CHARS.indexOf(s.charAt(i + 2)) : 0;
            int c4 = (i + 3 < s.length()) ? BASE64_CHARS.indexOf(s.charAt(i + 3)) : 0;
            
            int triple = (c1 << 18) | (c2 << 12) | (c3 << 6) | c4;
            
            if (ri < result.length) result[ri++] = (byte) ((triple >> 16) & 0xFF);
            if (ri < result.length) result[ri++] = (byte) ((triple >> 8) & 0xFF);
            if (ri < result.length) result[ri++] = (byte) (triple & 0xFF);
        }
        return result;
    }

    private static byte[] gzipCompress(byte[] data) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        GZIPOutputStream gos = new GZIPOutputStream(bos);
        gos.write(data);
        gos.close();
        return bos.toByteArray();
    }

    private static byte[] gzipDecompress(byte[] data) throws IOException {
        ByteArrayInputStream bis = new ByteArrayInputStream(data);
        GZIPInputStream gis = new GZIPInputStream(bis);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int len;
        while ((len = gis.read(buffer)) > 0) {
            bos.write(buffer, 0, len);
        }
        gis.close();
        return bos.toByteArray();
    }
}

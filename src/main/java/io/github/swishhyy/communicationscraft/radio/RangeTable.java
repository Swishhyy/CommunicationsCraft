package io.github.swishhyy.communicationscraft.radio;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Antenna height to radius, linear between the listed points. */
public final class RangeTable {
    private final TreeMap<Integer, Integer> points = new TreeMap<>();

    /** Each entry is "height:radius". */
    public RangeTable(List<? extends String> entries) {
        for (String entry : entries) {
            if (!isValid(entry)) throw new IllegalArgumentException("Expected height:radius, got " + entry);
            String[] parts = entry.split(":");
            points.put(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()));
        }
    }

    public static boolean isValid(Object entry) {
        return entry instanceof String s && s.matches("\\s*\\d{1,5}\\s*:\\s*\\d{1,8}\\s*");
    }

    public int radius(int height) {
        if (height <= 0 || points.isEmpty()) return 0;
        Map.Entry<Integer, Integer> low = points.floorEntry(height);
        Map.Entry<Integer, Integer> high = points.ceilingEntry(height);
        if (low == null) return high.getValue();
        if (high == null || low.getKey().equals(high.getKey())) return low.getValue();
        double t = (double) (height - low.getKey()) / (high.getKey() - low.getKey());
        return (int) Math.round(low.getValue() + t * (high.getValue() - low.getValue()));
    }
}
